#include "macos_desktop.h"


@implementation CustomView

- (instancetype)initWithCallbacks:(CallbackContainer * _Nonnull)callbacks {
    self = [super initWithFrame:NSMakeRect(0, 0, 100, 100)];
    if (!self) return nil;

    _callbacks = callbacks;
    tabletTools = [NSMutableDictionary dictionary];
    presses = [NSMutableDictionary dictionary];
    cursor = [NSCursor arrowCursor];
    self.clipsToBounds = YES;
    [self updateTrackingAreas];

    DirectTouchRecognizer *recognizer = [[DirectTouchRecognizer alloc] init];
    [self addGestureRecognizer:recognizer];

    return self;
}

- (int32_t) getModifierKeys {
    int32_t result = 0;
    NSEventModifierFlags flags = NSEvent.modifierFlags;
    if(NSEventModifierFlagOption & flags)  result |= 1;
    if(NSEventModifierFlagControl & flags) result |= 2;
    if(NSEventModifierFlagShift & flags)   result |= 4;
    if(NSEventModifierFlagCommand & flags) result |= 8;
    return result;
}

- (BOOL) isModifierKeyPressedForEvent:(NSEvent*)event {
    NSEventModifierFlags flags = event.modifierFlags;
    NSUInteger leftMask, rightMask, groupMask;
    BOOL isLeft;

    switch (event.keyCode) {
        case kVK_Shift:
        case kVK_RightShift:
            leftMask = NX_DEVICELSHIFTKEYMASK;
            rightMask = NX_DEVICERSHIFTKEYMASK;
            groupMask = NSEventModifierFlagShift;
            isLeft = event.keyCode == kVK_Shift;
            break;

        case kVK_Control:
        case kVK_RightControl:
            leftMask = NX_DEVICELCTLKEYMASK;
            rightMask = NX_DEVICERCTLKEYMASK;
            groupMask = NSEventModifierFlagControl;
            isLeft = event.keyCode == kVK_Control;
            break;

        case kVK_Option:
        case kVK_RightOption:
            leftMask = NX_DEVICELALTKEYMASK;
            rightMask = NX_DEVICERALTKEYMASK;
            groupMask = NSEventModifierFlagOption;
            isLeft = event.keyCode == kVK_Option;
            break;

        case kVK_Command:
        case kVK_RightCommand:
            leftMask = NX_DEVICELCMDKEYMASK;
            rightMask = NX_DEVICERCMDKEYMASK;
            groupMask = NSEventModifierFlagCommand;
            isLeft = event.keyCode == kVK_Command;
            break;

        case kVK_CapsLock:
            return (flags & NSEventModifierFlagCapsLock) != 0;

        default:
            return NO;
    }

    BOOL groupPressed = (flags & groupMask) != 0;
    BOOL anySidePressed = (flags & (leftMask | rightMask)) != 0;
    if (groupPressed != anySidePressed) return groupPressed;

    return (flags & (isLeft ? leftMask : rightMask)) != 0;
}

/* ====================
      Window events
   ==================== */

- (BOOL) windowShouldClose:(NSWindow*)sender {
    return [self.callbacks.onClosing invoke];
}

- (void) windowWillClose:(NSNotification*)notification {
    [self.callbacks.onClosed invoke];
}

- (void) windowDidResize:(NSNotification*)notification {
    NSSize size = self.bounds.size;
    [self.callbacks.onResize invoke:size.width
                             height:size.height];
}

- (void) windowDidMove:(NSNotification*)notification {
    NSWindow* window = self.window;
    NSScreen* primaryScreen = NSScreen.screens.firstObject;
    if (!window || !primaryScreen) return;

    NSRect frame = window.frame;
    CGFloat top = NSMaxY(primaryScreen.frame) - primaryScreen.safeAreaInsets.top;
    [self.callbacks.onMove invoke:NSMinX(frame)
                                y:top - NSMaxY(frame)];
}

- (void) windowDidBecomeKey:(NSNotification*)notification {
    [self.callbacks.onFocus invoke:YES];
}

- (void) windowDidResignKey:(NSNotification*)notification {
    [self.callbacks.onFocus invoke:NO];
}

- (void) windowDidChangeScreen:(NSNotification*)notification {
    NSWindow* window = notification.object;
    NSScreen* screen = window.screen;
    if (screen)
        [self.callbacks.onDisplayChanged invoke:displayIdForScreen(screen)];
}

- (void) windowDidChangeBackingProperties:(NSNotification*)notification {
    NSWindow* window = notification.object;
    CGFloat scale = window.backingScaleFactor;
    NSNumber* oldScale = notification.userInfo[NSBackingPropertyOldScaleFactorKey];

    if (oldScale != nil && oldScale.doubleValue == scale)
        return;

    [self.callbacks.onDpiChanged invoke:scale];
}

/* ====================
       Mouse events
   ==================== */

- (NSPoint) positionInViewForEvent:(NSEvent*)event {
    return [self convertPoint:event.locationInWindow
                     fromView:nil];
}

- (TabletTool*) toolForDevice:(NSUInteger)deviceId {
    NSNumber* key = @(deviceId);
    TabletTool* tool = tabletTools[key];
    if (!tool) {
        tool = [TabletTool new];
        tool->sample.type = PointerType_PEN;
        tabletTools[key] = tool;
    }
    return tool;
}

- (PointerSample) sampleForEvent:(NSEvent*)event {
    PointerSample sample = {
        .type = PointerType_MOUSE,
        .position = [self positionInViewForEvent:event]
    };

    if (event.type == NSEventTypeTabletPoint || event.subtype == NSEventSubtypeTabletPoint) {
        TabletTool* tool = [self toolForDevice:event.deviceID];
        NSPoint tilt = event.tilt;

        sample.deviceId = (int32_t) event.deviceID;
        sample.id = ~sample.deviceId;
        sample.type = tool->sample.type;
        sample.tiltX = tilt.x * 90;
        sample.tiltY = tilt.y * 90;
        sample.twist = fmodf(event.rotation, 360);
        if (sample.twist < 0)
            sample.twist += 360;
        sample.distance = event.absoluteZ;
        sample.pressure = event.pressure;
        tool->sample = sample;
    } else if (event.type != NSEventTypeMouseMoved)
        sample.pressure = event.pressure;

    return sample;
}

- (void) sendPointer:(PointerSample)p callback:(OnPointerCallback*)callback {
    if (disabled) return;
    [callback invoke:p.id
            deviceId:p.deviceId
                type:p.type
                   x:p.position.x
                   y:NSMaxY(self.bounds) - p.position.y
            pressure:p.pressure
               tiltX:p.tiltX
               tiltY:p.tiltY
               twist:p.twist
            distance:p.distance
               width:1
              height:1
           modifiers:[self getModifierKeys]];
}

- (void) sendButton:(int32_t)button
            pointer:(PointerSample)p
             clicks:(int32_t)clicks
           callback:(OnPointerButtonCallback*)callback {
    if (disabled) return;
    [callback invoke:p.id
            deviceId:p.deviceId
                type:p.type
                   x:p.position.x
                   y:NSMaxY(self.bounds) - p.position.y
              button:button
            pressure:p.pressure
               tiltX:p.tiltX
               tiltY:p.tiltY
               twist:p.twist
            distance:p.distance
               width:1
              height:1
              clicks:clicks
           modifiers:[self getModifierKeys]];
}

- (void) tabletProximity:(NSEvent*)event {
    NSNumber* key = @(event.deviceID);
    if (event.isEnteringProximity) {
        TabletTool* tool = [self toolForDevice:event.deviceID];
        switch (event.pointingDeviceType) {
            case NSPointingDeviceTypeEraser:
                tool->sample.type = PointerType_ERASER;
                break;
            case NSPointingDeviceTypeCursor:
                tool->sample.type = PointerType_MOUSE;
                break;
            default:
                tool->sample.type = PointerType_PEN;
                break;
        }
    } else {
        TabletTool* tool = tabletTools[key];
        [tabletTools removeObjectForKey:key];
        if (tool && tool->sample.id < 0) {
            [self sendPointer:tool->sample
                     callback:self.callbacks.onPointerLeave];
        }
    }
}

- (void) tabletPoint:(NSEvent*)event {
    [self sendPointer:[self sampleForEvent:event]
             callback:self.callbacks.onPointerMove];
}

- (void) mouseEntered:(NSEvent*)event {
    PointerSample p = { .position = [self positionInViewForEvent:event], .type = PointerType_MOUSE };
    [self sendPointer:p
             callback:self.callbacks.onPointerEnter];
}

- (void) mouseExited:(NSEvent*)event {
    PointerSample p = { .position = [self positionInViewForEvent:event], .type = PointerType_MOUSE };
    [self sendPointer:p
             callback:self.callbacks.onPointerLeave];

    for (TabletTool* tool in tabletTools.allValues) {
        if (tool->sample.id >= 0)
            continue;
        tool->sample.position = p.position;
        [self sendPointer:tool->sample
                 callback:self.callbacks.onPointerLeave];
    }
}

- (void) mouseMoved:(NSEvent*)event {
    if (event.subtype == NSEventSubtypeTabletProximity) {
        [self tabletProximity:event];
        return;
    }
    if (NSPointInRect([self positionInViewForEvent:event], self.visibleRect)) {
        [self sendPointer:[self sampleForEvent:event]
                 callback:self.callbacks.onPointerMove];
    }
}

- (void) mouseDown:(NSEvent*)event {
    if (disabled) return;
    PointerSample p = [self sampleForEvent:event];
    int32_t button = (int32_t)event.buttonNumber;

    presses[pressKey(p.id, button)] = [[ClickPress alloc] initAt:p.position];
    [self sendButton:button
             pointer:p
              clicks:(int32_t)event.clickCount
            callback:self.callbacks.onPointerDown];
}

- (void) mouseDragged:(NSEvent*)event {
    PointerSample p = [self sampleForEvent:event];
    NSNumber* key = pressKey(p.id, (int32_t)event.buttonNumber);

    if (![presses[key] contains:p.position])
        [presses removeObjectForKey:key];
    [self sendPointer:p
             callback:self.callbacks.onPointerMove];
}

- (void) mouseUp:(NSEvent*)event {
    PointerSample p = [self sampleForEvent:event];
    int32_t button = (int32_t) event.buttonNumber;
    NSNumber* key = pressKey(p.id, button);
    BOOL click = [presses[key] contains:p.position] && NSPointInRect(p.position, self.visibleRect);

    [presses removeObjectForKey:key];
    int32_t count = (int32_t) event.clickCount;

    [self sendButton:button
             pointer:p
              clicks:count
            callback:self.callbacks.onPointerUp];
    if (click && count > 0) {
        [self sendButton:button
                 pointer:p
                  clicks:count
                callback:self.callbacks.onPointerClick];
    }
}

- (void) rightMouseDown:(NSEvent*)event    { [self mouseDown:event]; }
- (void) rightMouseDragged:(NSEvent*)event { [self mouseDragged:event]; }
- (void) rightMouseUp:(NSEvent*)event      { [self mouseUp:event]; }
- (void) otherMouseDown:(NSEvent*)event    { [self mouseDown:event]; }
- (void) otherMouseDragged:(NSEvent*)event { [self mouseDragged:event]; }
- (void) otherMouseUp:(NSEvent*)event      { [self mouseUp:event]; }

- (void) sendTouchpad:(OnTouchpadCallback*)callback
             position:(NSPoint)pos {
    [callback invoke:0
            deviceId:0
                type:PointerType_MOUSE
                   x:pos.x
                   y:NSMaxY(self.bounds) - pos.y
           modifiers:[self getModifierKeys]];
}

- (void) magnifyWithEvent:(NSEvent *)event {
    if(disabled) return;
    const NSPoint pos = [self positionInViewForEvent:event];

    // Begin
    if (event.phase == NSEventPhaseBegan){
        sumScale = 1;
        [self sendTouchpad:self.callbacks.onTouchpadZoomBegin
                  position:pos];
    }

    // Action
    sumScale += event.magnification;
    [self.callbacks.onTouchpadZoom invoke:0
                                 deviceId:0
                                     type:PointerType_MOUSE
                                        x:pos.x
                                        y:NSMaxY(self.bounds) - pos.y
                                     data:sumScale
                                modifiers:[self getModifierKeys]];

    // End
    if (event.phase & (NSEventPhaseEnded | NSEventPhaseCancelled)) {
        [self sendTouchpad:self.callbacks.onTouchpadZoomEnd
                  position:pos];
    }
}

- (void) rotateWithEvent:(NSEvent *)event {
    if(disabled) return;
    const NSPoint pos = [self positionInViewForEvent:event];

    // Begin
    if (event.phase == NSEventPhaseBegan){
        sumRotation = 0;
        [self sendTouchpad:self.callbacks.onTouchpadRotationBegin
                  position:pos];
    }

    // Action
    sumRotation += event.rotation;
    [self.callbacks.onTouchpadRotation invoke:0
                                     deviceId:0
                                         type:PointerType_MOUSE
                                            x:pos.x
                                            y:NSMaxY(self.bounds) - pos.y
                                         data:sumRotation
                                    modifiers:[self getModifierKeys]];

    // End
    if (event.phase & (NSEventPhaseEnded | NSEventPhaseCancelled)) {
        [self sendTouchpad:self.callbacks.onTouchpadRotationEnd
                  position:pos];
    }
}

- (void) scrollWheel:(NSEvent *)event {
    if(disabled) return;
    const NSPoint pos = [self positionInViewForEvent:event];

    [self.callbacks.onPointerScroll invoke:0
                                  deviceId:0
                                      type:PointerType_MOUSE
                                         x:pos.x
                                         y:NSMaxY(self.bounds) - pos.y
                                    deltaX:event.scrollingDeltaX
                                    deltaY:event.scrollingDeltaY
                                 modifiers:[self getModifierKeys]];
}

/* ====================
          Cursor
   ==================== */

- (BOOL) acceptsFirstResponder {
    return YES;
}

- (BOOL) wantsUpdateLayer {
    return YES;
}

- (BOOL) acceptsFirstMouse:(NSEvent*)event {
    return YES;
}

- (void) windowDidUpdate:(NSNotification*)notification {
    NSWindow* window = self.window;
    if (!(window.styleMask & NSWindowStyleMaskFullScreen) || !window.isKeyWindow) return;

    // The full-screen title bar uses a separate window
    NSEvent* event = NSApp.currentEvent;
    if (event.type != NSEventTypeMouseEntered && event.type != NSEventTypeMouseExited) return;
    if (event.window == window || NSCursor.currentCursor == cursor) return;

    NSPoint mouse = NSEvent.mouseLocation;
    if ([NSWindow windowNumberAtPoint:mouse belowWindowWithWindowNumber:0] != window.windowNumber) return;

    NSPoint point = [self convertPoint:[window convertPointFromScreen:mouse] fromView:nil];
    if (NSPointInRect(point, self.visibleRect))
        [window invalidateCursorRectsForView:self];
}

- (void) resetCursorRects {
    [super resetCursorRects];
    [self addCursorRect:self.visibleRect
                 cursor:cursor ?: NSCursor.arrowCursor];
}

- (void) updateTrackingAreas {
    if (trackingArea != nil)
        [self removeTrackingArea:trackingArea];

    const NSTrackingAreaOptions options = NSTrackingMouseEnteredAndExited |
                                          NSTrackingActiveInKeyWindow |
                                          NSTrackingEnabledDuringMouseDrag |
                                          NSTrackingInVisibleRect |
                                          NSTrackingAssumeInside;

    trackingArea = [[NSTrackingArea alloc] initWithRect:self.bounds
                                                options:options
                                                  owner:self
                                               userInfo:nil];
    [self addTrackingArea:trackingArea];
    [super updateTrackingAreas];
}

/* ====================
          Keyboard
   ==================== */

- (void) keyDown:(NSEvent*)event {
    if(disabled) return;

    int32_t key = translateKey(event.keyCode);
    KTString* characters = [[KTString alloc] initWithNSString:event.characters];
    int32_t modifiers = [self getModifierKeys];

    if (!event.isARepeat) {
        [self.callbacks.onKeyDown invoke:key
                                deviceId:0
                              nativeCode:event.keyCode
                              characters:characters
                               modifiers:modifiers];
    }

    [self.callbacks.onKeyTyped invoke:key
                             deviceId:0
                           nativeCode:event.keyCode
                           characters:characters
                            modifiers:modifiers];
}

- (void) flagsChanged:(NSEvent*)event{
    if(disabled) return;
    if ([self isModifierKeyPressedForEvent:event]) {
        [self.callbacks.onKeyDown invoke:translateKey(event.keyCode)
                                deviceId:0
                              nativeCode:event.keyCode
                              characters:nil
                               modifiers:[self getModifierKeys]];
    } else {
        [self.callbacks.onKeyUp invoke:translateKey(event.keyCode)
                              deviceId:0
                            nativeCode:event.keyCode
                            characters:nil
                             modifiers:[self getModifierKeys]];
    }
}

- (void) keyUp:(NSEvent*)event{
    if(disabled) return;
    [self.callbacks.onKeyUp invoke:translateKey(event.keyCode)
                          deviceId:0
                        nativeCode:event.keyCode
                        characters:[[KTString alloc] initWithNSString:event.characters]
                         modifiers:[self getModifierKeys]];
}

@end
