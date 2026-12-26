#include "macos_desktop.h"

@implementation TabletTool
@end

@implementation ClickPress

- (instancetype) initAt:(NSPoint)position {
    self = [super init];
    if (self) {
        start = position;
        tolerance = [[NSPressGestureRecognizer alloc] initWithTarget:nil action:nil].allowableMovement;
    }
    return self;
}

- (BOOL) contains:(NSPoint)position {
    return hypot(position.x - start.x, position.y - start.y) <= tolerance;
}

- (BOOL) matchesTap:(NSValue*)previous
                 at:(NSPoint)position {
    if (!previous)
        return NO;
    NSPoint point = previous.pointValue;
    return hypot(position.x - point.x, position.y - point.y) <= tolerance;
}
@end

@implementation DirectTouchRecognizer {
    NSMutableDictionary<id<NSCopying>, NSNumber*>* fingerIds;
    NSTimeInterval lastTap;
    NSValue* lastPosition;
    int32_t tapCount, lastDevice;
}

- (instancetype) init {
    self = [super initWithTarget:nil action:nil];
    fingerIds = [NSMutableDictionary dictionary];
    self.allowedTouchTypes = NSTouchTypeMaskDirect;
    return self;
}

- (CustomView*) customView {
    return ((CustomView*) self.view);
}

- (int32_t) registerId:(id<NSCopying>)touch {
    int32_t cur_id = 1;
    while(true) {
        for(id key in fingerIds) {
            if([fingerIds objectForKey:key].intValue == cur_id)
                goto next_id;
        }
        break;
        next_id: cur_id++;
    }
    fingerIds[touch] = @(cur_id);
    return cur_id;
}

- (PointerSample) sampleForTouch:(NSTouch*)touch pointerId:(int32_t)pointerId {
    return (PointerSample){
            .id = pointerId,
            .deviceId = (int32_t)[touch.device hash],
            .type = PointerType_TOUCH,
            .position = [touch locationInView:self.view]
    };
}

- (void) touchesBeganWithEvent:(NSEvent *)event {
    BOOL processed = NO;
    BOOL hasActivePointers = fingerIds.count > 0;

    for (NSTouch* touch in [event touchesMatchingPhase:NSTouchPhaseBegan inView:self.view]) {
        if (fingerIds[touch.identity] != nil)
            continue;
        int32_t pointerId = [self registerId:touch.identity];

        CustomView* view = [self customView];
        if (!view)
            continue;

        PointerSample p = [self sampleForTouch:touch
                                     pointerId:pointerId];
        view->presses[pressKey(p.id, 0)] = [[ClickPress alloc] initAt:p.position];

        [view sendPointer:p
                 callback:view.callbacks.onPointerEnter];
        [view sendButton:0
                 pointer:p
                  clicks:0
                callback:view.callbacks.onPointerDown];
        processed = true;
    }
    if(processed) {
        self.state = hasActivePointers ?
                     NSGestureRecognizerStateChanged :
                     NSGestureRecognizerStateBegan;
    }
}

- (void) touchesMovedWithEvent:(NSEvent *)event {
    BOOL processed = NO;
    for (NSTouch *touch in [event touchesMatchingPhase:NSTouchPhaseMoved inView:self.view]) {
        NSNumber* pointerId = fingerIds[touch.identity];
        if (pointerId == nil)
            continue;

        CustomView* view = [self customView];
        if (!view)
            continue;

        PointerSample p = [self sampleForTouch:touch
                                     pointerId:pointerId.intValue];
        NSNumber* key = pressKey(p.id, 0);
        if (![view->presses[key] contains:p.position])
            [view->presses removeObjectForKey:key];

        [view sendPointer:p
                 callback:view.callbacks.onPointerMove];
        processed = true;
    }
    if(processed)
        self.state = NSGestureRecognizerStateChanged;
}

- (void) touchesEndedWithEvent:(NSEvent *)event {
    BOOL processed = NO;
    for (NSTouch *touch in [event touchesMatchingPhase:NSTouchPhaseEnded inView:self.view]) {
        NSNumber* pointerId = fingerIds[touch.identity];
        if (pointerId == nil)
            continue;

        CustomView* view = [self customView];
        if (!view)
            continue;

        PointerSample p = [self sampleForTouch:touch
                                     pointerId:pointerId.intValue];
        NSNumber* key = pressKey(p.id, 0);
        ClickPress* press = view->presses[key];
        BOOL click = [press contains:p.position] && NSPointInRect(p.position, view.visibleRect);
        [view->presses removeObjectForKey:key];

        [view sendButton:0
                 pointer:p
                  clicks:0
                callback:view.callbacks.onPointerUp];
        if (click) {
            BOOL repeat = lastDevice == p.deviceId
                    && event.timestamp - lastTap <= NSEvent.doubleClickInterval
                    && [press matchesTap:lastPosition at:p.position];
            tapCount = repeat ? tapCount + 1 : 1;
            lastTap = event.timestamp;
            lastDevice = p.deviceId;
            lastPosition = [NSValue valueWithPoint:p.position];

            [view sendButton:0
                     pointer:p
                      clicks:tapCount
                    callback:view.callbacks.onPointerClick];
        } else lastPosition = nil;

        [view sendPointer:p
                 callback:view.callbacks.onPointerLeave];
        [fingerIds removeObjectForKey:touch.identity];
        processed = true;
    }
    if(processed) {
        self.state = fingerIds.count == 0 ?
                     NSGestureRecognizerStateEnded :
                     NSGestureRecognizerStateChanged;
    }
}

- (void) touchesCancelledWithEvent:(NSEvent *)event {
    BOOL processed = NO;
    for (NSTouch *touch in [event touchesMatchingPhase:NSTouchPhaseCancelled inView:self.view]) {
        NSNumber* pointerId = fingerIds[touch.identity];
        if (pointerId == nil)
            continue;

        CustomView* view = [self customView];
        if (!view)
            continue;

        lastPosition = nil;
        [view->presses removeObjectForKey:pressKey(pointerId.intValue, 0)];
        if (!view->disabled) {
            [view.callbacks.onPointerCancel invoke:pointerId.intValue
                                          deviceId:(int32_t)[touch.device hash]
                                         modifiers:[view getModifierKeys]];
        }
        [fingerIds removeObjectForKey:touch.identity];
        processed = true;
    }
    if(processed) {
        self.state = fingerIds.count == 0 ?
                     NSGestureRecognizerStateCancelled :
                     NSGestureRecognizerStateChanged;
    }
}

- (void) reset {
    [super reset];
    [fingerIds removeAllObjects];
}
@end
