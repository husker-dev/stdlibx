#import <nativekt.h>
#import "macos_utils.h"
#import "liquid_glass_hack.h"

#import <stdio.h>
#import <math.h>
#import <stdint.h>
#import <string.h>

#import <Cocoa/Cocoa.h>
#import <Carbon/Carbon.h>
#import <IOKit/hidsystem/IOLLEvent.h>
#import <AppKit/AppKit.h>

static KTString* displayIdForScreen(NSScreen* screen) {
    NSNumber* number = screen.deviceDescription[@"NSScreenNumber"];
    return [[KTString alloc] initWithNSString:number.stringValue ?: @""];
}

// CustomAppDelegate
__attribute__((objc_runtime_name("Stdlibxwindow_CustomAppDelegate")))
@interface CustomAppDelegate : NSObject <NSApplicationDelegate>
@end

// CustomView
__attribute__((objc_runtime_name("Stdlibxwindow_CustomView")))
@interface CustomView : NSView <NSWindowDelegate> {
@public
    float sumScale;
    float sumRotation;
    
    NSCursor* cursor;
    NSTrackingArea* trackingArea;
    BOOL disabled;
}
@property (nonatomic, strong) CallbackContainer* _Nullable callbacks;

- (instancetype)initWithCallbacks:(CallbackContainer* _Nonnull)callbacks;

- (void) sendMouseEventWithPointerId:(int32_t)pointerId
                                type:(PointerType)type
                            position:(NSPoint)position
                            callback:(OnPointerCallback*)callback;

- (void) sendMouseButtonEventWithPointerId:(int32_t)pointerId
                                      type:(PointerType)type
                                  position:(NSPoint)position
                                    button:(int32_t)button
                                  callback:(OnPointerButtonCallback*)callback;
@end

// DirectTouchRecognizer
__attribute__((objc_runtime_name("Stdlibxwindow_DirectTouchRecognizer")))
@interface DirectTouchRecognizer : NSGestureRecognizer
@end

// CoreCursor
__attribute__((objc_runtime_name("Stdlibxwindow_CoreCursor")))
@interface CoreCursor : NSCursor
@property (nonatomic, readonly) int64_t _coreCursorType;
- (instancetype) initWithCoreCursorType:(int64_t)type;
@end

// ========================

@implementation CustomAppDelegate
-(BOOL) applicationSupportsSecureRestorableState:(NSApplication*)app{
    return YES;
}
@end

@implementation CustomView

- (instancetype)initWithCallbacks:(CallbackContainer * _Nonnull)callbacks {
    self = [super initWithFrame:NSMakeRect(0, 0, 100, 100)];
    if (!self) return nil;

    _callbacks = callbacks;
    self->cursor = [NSCursor arrowCursor];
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

- (VirtualKey) translateKey:(int)key {
    switch(key){
        case kVK_Space:             return VirtualKey_SPACE;
        case kVK_ANSI_Quote:        return VirtualKey_APOSTROPHE;
        case kVK_ANSI_Comma:        return VirtualKey_COMMA;
        case kVK_ANSI_Minus:        return VirtualKey_MINUS;
        case kVK_ANSI_Period:       return VirtualKey_PERIOD;
        case kVK_ANSI_Slash:        return VirtualKey_SLASH;

        case kVK_ANSI_0:            return VirtualKey_NUM_0;
        case kVK_ANSI_1:            return VirtualKey_NUM_1;
        case kVK_ANSI_2:            return VirtualKey_NUM_2;
        case kVK_ANSI_3:            return VirtualKey_NUM_3;
        case kVK_ANSI_4:            return VirtualKey_NUM_4;
        case kVK_ANSI_5:            return VirtualKey_NUM_5;
        case kVK_ANSI_6:            return VirtualKey_NUM_6;
        case kVK_ANSI_7:            return VirtualKey_NUM_7;
        case kVK_ANSI_8:            return VirtualKey_NUM_8;
        case kVK_ANSI_9:            return VirtualKey_NUM_9;

        case kVK_ANSI_Semicolon:    return VirtualKey_SEMICOLON;
        case kVK_ANSI_Equal:        return VirtualKey_EQUAL;

        case kVK_ANSI_A:            return VirtualKey_A;
        case kVK_ANSI_B:            return VirtualKey_B;
        case kVK_ANSI_C:            return VirtualKey_C;
        case kVK_ANSI_D:            return VirtualKey_D;
        case kVK_ANSI_E:            return VirtualKey_E;
        case kVK_ANSI_F:            return VirtualKey_F;
        case kVK_ANSI_G:            return VirtualKey_G;
        case kVK_ANSI_H:            return VirtualKey_H;
        case kVK_ANSI_I:            return VirtualKey_I;
        case kVK_ANSI_J:            return VirtualKey_J;
        case kVK_ANSI_K:            return VirtualKey_K;
        case kVK_ANSI_L:            return VirtualKey_L;
        case kVK_ANSI_M:            return VirtualKey_M;
        case kVK_ANSI_N:            return VirtualKey_N;
        case kVK_ANSI_O:            return VirtualKey_O;
        case kVK_ANSI_P:            return VirtualKey_P;
        case kVK_ANSI_Q:            return VirtualKey_Q;
        case kVK_ANSI_R:            return VirtualKey_R;
        case kVK_ANSI_S:            return VirtualKey_S;
        case kVK_ANSI_T:            return VirtualKey_T;
        case kVK_ANSI_U:            return VirtualKey_U;
        case kVK_ANSI_V:            return VirtualKey_V;
        case kVK_ANSI_W:            return VirtualKey_W;
        case kVK_ANSI_X:            return VirtualKey_X;
        case kVK_ANSI_Y:            return VirtualKey_Y;
        case kVK_ANSI_Z:            return VirtualKey_Z;

        case kVK_ANSI_LeftBracket:  return VirtualKey_LEFT_BRACKET;
        case kVK_ANSI_Backslash:    return VirtualKey_BACKSLASH;
        case kVK_ANSI_RightBracket: return VirtualKey_RIGHT_BRACKET;
        case kVK_ANSI_Grave:        return VirtualKey_GRAVE_ACCENT;
        case kVK_Escape:            return VirtualKey_ESCAPE;
        case kVK_Return:            return VirtualKey_ENTER;
        case kVK_Tab:               return VirtualKey_TAB;
        case kVK_Delete:            return VirtualKey_BACKSPACE;
        case kVK_ForwardDelete:     return VirtualKey_DELETE;

        case kVK_RightArrow:        return VirtualKey_RIGHT;
        case kVK_LeftArrow:         return VirtualKey_LEFT;
        case kVK_DownArrow:         return VirtualKey_DOWN;
        case kVK_UpArrow:           return VirtualKey_UP;

        case kVK_PageUp:            return VirtualKey_PAGE_UP;
        case kVK_PageDown:          return VirtualKey_PAGE_DOWN;
        case kVK_Home:              return VirtualKey_HOME;
        case kVK_End:               return VirtualKey_END;
        case kVK_CapsLock:          return VirtualKey_CAPS_LOCK;

        case kVK_F1:                return VirtualKey_F1;
        case kVK_F2:                return VirtualKey_F2;
        case kVK_F3:                return VirtualKey_F3;
        case kVK_F4:                return VirtualKey_F4;
        case kVK_F5:                return VirtualKey_F5;
        case kVK_F6:                return VirtualKey_F6;
        case kVK_F7:                return VirtualKey_F7;
        case kVK_F8:                return VirtualKey_F8;
        case kVK_F9:                return VirtualKey_F9;
        case kVK_F10:               return VirtualKey_F10;
        case kVK_F11:               return VirtualKey_F11;
        case kVK_F12:               return VirtualKey_F12;
        case kVK_F13:               return VirtualKey_F13;
        case kVK_F14:               return VirtualKey_F14;
        case kVK_F15:               return VirtualKey_F15;
        case kVK_F16:               return VirtualKey_F16;
        case kVK_F17:               return VirtualKey_F17;
        case kVK_F18:               return VirtualKey_F18;
        case kVK_F19:               return VirtualKey_F19;
        case kVK_F20:               return VirtualKey_F20;

        case kVK_ANSI_Keypad0:      return VirtualKey_KP_0;
        case kVK_ANSI_Keypad1:      return VirtualKey_KP_1;
        case kVK_ANSI_Keypad2:      return VirtualKey_KP_2;
        case kVK_ANSI_Keypad3:      return VirtualKey_KP_3;
        case kVK_ANSI_Keypad4:      return VirtualKey_KP_4;
        case kVK_ANSI_Keypad5:      return VirtualKey_KP_5;
        case kVK_ANSI_Keypad6:      return VirtualKey_KP_6;
        case kVK_ANSI_Keypad7:      return VirtualKey_KP_7;
        case kVK_ANSI_Keypad8:      return VirtualKey_KP_8;
        case kVK_ANSI_Keypad9:      return VirtualKey_KP_9;
        case kVK_ANSI_KeypadDecimal:  return VirtualKey_KP_DECIMAL;
        case kVK_ANSI_KeypadDivide:   return VirtualKey_KP_DIVIDE;
        case kVK_ANSI_KeypadMultiply: return VirtualKey_KP_MULTIPLY;
        case kVK_ANSI_KeypadMinus:    return VirtualKey_KP_SUBTRACT;
        case kVK_ANSI_KeypadPlus:     return VirtualKey_KP_ADD;
        case kVK_ANSI_KeypadEnter:    return VirtualKey_KP_ENTER;
        case kVK_ANSI_KeypadEquals:   return VirtualKey_KP_EQUAL;

        case kVK_Shift:             return VirtualKey_LEFT_SHIFT;
        case kVK_Control:           return VirtualKey_LEFT_CONTROL;
        case kVK_Option:            return VirtualKey_LEFT_ALT;
        case kVK_RightShift:        return VirtualKey_RIGHT_SHIFT;
        case kVK_RightControl:      return VirtualKey_RIGHT_CONTROL;
        case kVK_RightOption:       return VirtualKey_RIGHT_ALT;

        case kVK_Command:           return VirtualKey_LEFT_COMMAND;
        case kVK_RightCommand:      return VirtualKey_RIGHT_COMMAND;
    }
    return VirtualKey_UNKNOWN;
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

    if (oldScale != nil && oldScale.doubleValue == scale) return;

    [self.callbacks.onDpiChanged invoke:scale];
}

/* ====================
       Mouse events
   ==================== */

- (void) sendMouseEventWithPointerId:(int32_t)pointerId
                                type:(PointerType)type
                            position:(NSPoint)position
                            callback:(OnPointerCallback*)callback
{
    if(disabled) return;
    [callback invoke:pointerId
                type:type
                   x:position.x
                   y:NSMaxY(self.bounds) - position.y
           modifiers:[self getModifierKeys]];
}

- (void) sendMouseButtonEventWithPointerId:(int32_t)pointerId
                                      type:(PointerType)type
                                  position:(NSPoint)position
                                    button:(int32_t)button
                                  callback:(OnPointerButtonCallback*)callback
{
    if(disabled) return;
    [callback invoke:pointerId
                type:type
                   x:position.x
                   y:NSMaxY(self.bounds) - position.y
              button:button
           modifiers:[self getModifierKeys]];
}

- (NSPoint) positionInViewForEvent:(NSEvent*)event {
    return [self convertPoint:event.locationInWindow fromView:nil];
}

- (void) mouseEntered:(NSEvent*)event {
    [self sendMouseEventWithPointerId:0
                                 type:PointerType_MOUSE
                             position:[self positionInViewForEvent:event]
                             callback:self.callbacks.onPointerEnter];
}

- (void) mouseMoved:(NSEvent*)event {
    NSPoint position = [self positionInViewForEvent:event];
    if (!NSPointInRect(position, self.visibleRect)) return;

    [self sendMouseEventWithPointerId:0
                                 type:PointerType_MOUSE
                             position:position
                             callback:self.callbacks.onPointerMove];
}

- (void) mouseExited:(NSEvent*)event {
    [self sendMouseEventWithPointerId:0
                                 type:PointerType_MOUSE
                             position:[self positionInViewForEvent:event]
                             callback:self.callbacks.onPointerLeave];
}

// Left button
- (void) mouseDown:(NSEvent*)event {
    [self sendMouseButtonEventWithPointerId:0
                                       type:PointerType_MOUSE
                                   position:[self positionInViewForEvent:event]
                                     button:(int32_t)event.buttonNumber
                                   callback:self.callbacks.onPointerDown];
}

- (void) mouseDragged:(NSEvent*)event {
    [self sendMouseEventWithPointerId:0
                                 type:PointerType_MOUSE
                             position:[self positionInViewForEvent:event]
                             callback:self.callbacks.onPointerMove];
}

- (void) mouseUp:(NSEvent*)event {
    [self sendMouseButtonEventWithPointerId:0
                                       type:PointerType_MOUSE
                                   position:[self positionInViewForEvent:event]
                                     button:(int32_t)event.buttonNumber
                                   callback:self.callbacks.onPointerUp];
}

// Right button
- (void) rightMouseDown:(NSEvent*)event {
    [self sendMouseButtonEventWithPointerId:0
                                       type:PointerType_MOUSE
                                   position:[self positionInViewForEvent:event]
                                     button:(int32_t)event.buttonNumber
                                   callback:self.callbacks.onPointerDown];
}

- (void) rightMouseDragged:(NSEvent*)event {
    [self sendMouseEventWithPointerId:0
                                 type:PointerType_MOUSE
                             position:[self positionInViewForEvent:event]
                             callback:self.callbacks.onPointerMove];
}

- (void) rightMouseUp:(NSEvent*)event {
    [self sendMouseButtonEventWithPointerId:0
                                       type:PointerType_MOUSE
                                   position:[self positionInViewForEvent:event]
                                     button:(int32_t)event.buttonNumber
                                   callback:self.callbacks.onPointerUp];
}

// Other button
- (void) otherMouseDown:(NSEvent*)event {
    [self sendMouseButtonEventWithPointerId:0
                                       type:PointerType_MOUSE
                                   position:[self positionInViewForEvent:event]
                                     button:(int32_t)event.buttonNumber
                                   callback:self.callbacks.onPointerDown];
}

- (void) otherMouseDragged:(NSEvent*)event {
    [self sendMouseEventWithPointerId:0
                                 type:PointerType_MOUSE
                             position:[self positionInViewForEvent:event]
                             callback:self.callbacks.onPointerMove];
}

- (void) otherMouseUp:(NSEvent*)event {
    [self sendMouseButtonEventWithPointerId:0
                                       type:PointerType_MOUSE
                                   position:[self positionInViewForEvent:event]
                                     button:(int32_t)event.buttonNumber
                                   callback:self.callbacks.onPointerUp];
}

// Gestures
- (void) magnifyWithEvent:(NSEvent *)event {
    if(disabled) return;
    const NSPoint pos = [self positionInViewForEvent:event];
    
    // Begin
    if (event.phase == NSEventPhaseBegan){
        sumScale = 1;
        [self sendMouseEventWithPointerId:0
                                     type:PointerType_MOUSE
                                 position:pos
                                 callback:self.callbacks.onPointerZoomBegin];
    }
    
    // Action
    sumScale += event.magnification;
    [self.callbacks.onPointerZoom invoke:0
                                    type:PointerType_MOUSE
                                       x:pos.x
                                       y:NSMaxY(self.bounds) - pos.y
                                    data:sumScale
                               modifiers:[self getModifierKeys]];
    
    // End
    if (event.phase & (NSEventPhaseEnded | NSEventPhaseCancelled)) {
        [self sendMouseEventWithPointerId:0
                                     type:PointerType_MOUSE
                                 position:pos
                                 callback:self.callbacks.onPointerZoomEnd];
    }
}

- (void) rotateWithEvent:(NSEvent *)event {
    if(disabled) return;
    const NSPoint pos = [self positionInViewForEvent:event];
    
    // Begin
    if (event.phase == NSEventPhaseBegan){
        sumRotation = 0;
        [self sendMouseEventWithPointerId:0
                                     type:PointerType_MOUSE
                                 position:pos
                                 callback:self.callbacks.onPointerRotationBegin];
    }
    
    // Action
    sumRotation += event.rotation;
    [self.callbacks.onPointerRotation invoke:0
                                        type:PointerType_MOUSE
                                           x:pos.x
                                           y:NSMaxY(self.bounds) - pos.y
                                        data:sumRotation
                                   modifiers:[self getModifierKeys]];
    
    // End
    if (event.phase & (NSEventPhaseEnded | NSEventPhaseCancelled)) {
        [self sendMouseEventWithPointerId:0
                                     type:PointerType_MOUSE
                                 position:pos
                                 callback:self.callbacks.onPointerRotationEnd];
    }
}

- (void) scrollWheel:(NSEvent *)event {
    if(disabled) return;
    const NSPoint pos = [self positionInViewForEvent:event];
    
    [self.callbacks.onPointerScroll invoke:0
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

    VirtualKey key = [self translateKey:event.keyCode];
    KTString* characters = [[KTString alloc] initWithNSString:event.characters];
    int32_t modifiers = [self getModifierKeys];

    if (!event.isARepeat) {
        [self.callbacks.onKeyDown invoke:key
                              nativeCode:event.keyCode
                              characters:characters
                               modifiers:modifiers];
    }

    [self.callbacks.onKeyTyped invoke:key
                           nativeCode:event.keyCode
                           characters:characters
                            modifiers:modifiers];
}

- (void) flagsChanged:(NSEvent*)event{
    if(disabled) return;
    if ([self isModifierKeyPressedForEvent:event]) {
        [self.callbacks.onKeyDown invoke:[self translateKey:event.keyCode]
                                nativeCode:event.keyCode
                                characters:nil
                                 modifiers:[self getModifierKeys]];
    } else {
        [self.callbacks.onKeyUp invoke:[self translateKey:event.keyCode]
                              nativeCode:event.keyCode
                              characters:nil
                               modifiers:[self getModifierKeys]];
    }
}

- (void) keyUp:(NSEvent*)event{
    if(disabled) return;
    [self.callbacks.onKeyUp invoke:[self translateKey:event.keyCode]
                        nativeCode:event.keyCode
                        characters:[[KTString alloc] initWithNSString:event.characters]
                         modifiers:[self getModifierKeys]];
}

@end


@implementation DirectTouchRecognizer {
    NSMutableDictionary<id<NSCopying>, NSNumber*>* fingerIds;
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

- (void) touchesBeganWithEvent:(NSEvent *)event {
    BOOL processed = NO;
    BOOL hasActivePointers = fingerIds.count > 0;
    
    for (NSTouch* touch in [event touchesMatchingPhase:NSTouchPhaseBegan inView:self.view]) {
        if (fingerIds[touch.identity] != nil) continue;
        int32_t pointerId = [self registerId:touch.identity];
        CustomView* view = [self customView];
        
        [view sendMouseEventWithPointerId:pointerId
                                     type:PointerType_TOUCH
                                 position:[touch locationInView:view]
                                 callback:view.callbacks.onPointerEnter];
        
        [view sendMouseButtonEventWithPointerId:pointerId
                                           type:PointerType_TOUCH
                                       position:[touch locationInView:view]
                                         button:0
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
        if (pointerId == nil) continue;
        CustomView* view = [self customView];

        [view sendMouseEventWithPointerId:pointerId.intValue
                                     type:PointerType_TOUCH
                                 position:[touch locationInView:view]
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
        if (pointerId == nil) continue;
        CustomView* view = [self customView];
        
        [view sendMouseButtonEventWithPointerId:pointerId.intValue
                                           type:PointerType_TOUCH
                                       position:[touch locationInView:view]
                                         button:0
                                       callback:view.callbacks.onPointerUp];
        
        [view sendMouseEventWithPointerId:pointerId.intValue
                                     type:PointerType_TOUCH
                                 position:[touch locationInView:view]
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
        if (pointerId == nil) continue;
        CustomView* view = [self customView];
        
        if (view != nil && !view->disabled)
            [view.callbacks.onPointerCancel invoke:pointerId.intValue
                                         modifiers:[view getModifierKeys]];
        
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


@implementation NativeKt (window)

+ (void) initApplication {
    [ThreadUtilities performOnMainThread:YES block:^{
        enableLiquidGlass();
        
        BOOL initialize = NSApp == nil;

        [NSApplication sharedApplication];
        [NSApp setActivationPolicy:NSApplicationActivationPolicyRegular];

        if (![NSApp delegate]) {
            static CustomAppDelegate* appDelegate;
            if (appDelegate == nil) appDelegate = [[CustomAppDelegate alloc] init];
            [NSApp setDelegate:appDelegate];
        }
        
        if (initialize) [NSApp finishLaunching];
    }];
}

+ (BOOL) isEventCompatibleThread {
    return NSThread.isMainThread;
}

+ (void) runOnEventCompatibleThread:(ApplicationThreadCallback* _Nonnull)runnable {
    [ThreadUtilities performOnMainThread:YES block:^{
        [runnable invoke];
    }];
}

+ (void) pollMessage {
    [ThreadUtilities performOnMainThread:YES block:^{
        for (;;) {
            NSEvent* event = [NSApp nextEventMatchingMask:NSEventMaskAny
                                                untilDate:NSDate.distantPast
                                                   inMode:NSDefaultRunLoopMode
                                                  dequeue:YES];
            if (event == nil) break;
            [NSApp sendEvent:event];
        }
    }];
}

+ (void) waitMessage:(int32_t)timeoutMs {
    [ThreadUtilities performOnMainThread:YES block:^{
        NSDate* date = timeoutMs == -1 ? [NSDate distantFuture] :
            [NSDate dateWithTimeIntervalSinceNow:timeoutMs / 1000.0];
        NSEvent* event = [NSApp nextEventMatchingMask:NSEventMaskAny
                                            untilDate:date
                                               inMode:NSDefaultRunLoopMode
                                              dequeue:YES];
        if (event == nil) return;

        [NSApp sendEvent:event];
        [self pollMessage];
    }];
}

+ (void) postEmptyMessage {
    NSEvent* event = [NSEvent otherEventWithType:NSEventTypeApplicationDefined
                                        location:NSMakePoint(0, 0)
                                   modifierFlags:0
                                       timestamp:0
                                    windowNumber:0
                                         context:nil
                                         subtype:0
                                           data1:0
                                           data2:0];
    [NSApp postEvent:event atStart:YES];
}
@end


@implementation CoreCursor
- (instancetype) initWithCoreCursorType:(int64_t)type {
    self = [super init];
    if (self) __coreCursorType = type;
    return self;
}
@end

static NSCursor* coreCursor(int64_t type) {
    return [[CoreCursor alloc] initWithCoreCursorType:type];
}

static NSCursor* cursorForType(Cursor type) {
    switch (type) {
        case Cursor_DEFAULT:     return NSCursor.arrowCursor;
        case Cursor_HAND:        return NSCursor.pointingHandCursor;
        case Cursor_TEXT:        return NSCursor.IBeamCursor;
        case Cursor_CROSSHAIR:   return NSCursor.crosshairCursor;
        case Cursor_NOT_ALLOWED: return NSCursor.operationNotAllowedCursor;

        // CoreCursor types for busy-but-clickable, help, and move.
        case Cursor_WAIT:
        case Cursor_PROGRESS:   return coreCursor(4);
        case Cursor_HELP:       return coreCursor(40);
        case Cursor_MOVE:
        case Cursor_SCROLL_ALL: return coreCursor(39);

        case Cursor_SIZE_VERTICAL_DOUBLE:
            if (@available(macOS 15.0, *)) return NSCursor.columnResizeCursor;
            return NSCursor.resizeLeftRightCursor;
        case Cursor_SIZE_HORIZONTAL_DOUBLE:
            if (@available(macOS 15.0, *)) return NSCursor.rowResizeCursor;
            return NSCursor.resizeUpDownCursor;

        case Cursor_SIZE_W:
        case Cursor_SCROLL_LEFT:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionLeft
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(38);
        case Cursor_SIZE_E:
        case Cursor_SCROLL_RIGHT:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionRight
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(27);
        case Cursor_SIZE_N:
        case Cursor_SCROLL_UP:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTop
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(31);
        case Cursor_SIZE_S:
        case Cursor_SCROLL_DOWN:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionBottom
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(36);

        case Cursor_SIZE_NE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopRight
                                                  inDirections:NSCursorFrameResizeDirectionsAll];
            }
            return coreCursor(30);
        case Cursor_SIZE_SE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopLeft
                                                  inDirections:NSCursorFrameResizeDirectionsAll];
            }
            return coreCursor(34);

        case Cursor_SCROLL_TOP_LEFT:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopLeft
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(33);
        case Cursor_SCROLL_TOP_RIGHT:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopRight
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(29);
        case Cursor_SCROLL_BOTTOM_LEFT:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionBottomLeft
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(37);
        case Cursor_SCROLL_BOTTOM_RIGHT:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionBottomRight
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(35);
    }
    return NSCursor.arrowCursor;
}

@implementation WindowHandle {
    NSWindow* window;
    CustomView* view;
}

+ (instancetype _Nonnull) create0:(CallbackContainer* _Nonnull)callbacks{
    WindowHandle* this = [self new];
    [ThreadUtilities performOnMainThread:YES block:^{
        // Create window
        NSWindow* window = [[NSWindow alloc] initWithContentRect:NSMakeRect(0, 0, 400, 400)
                                                       styleMask:NSWindowStyleMaskTitled | NSWindowStyleMaskClosable | NSWindowStyleMaskResizable | NSWindowStyleMaskMiniaturizable
                                                         backing:NSBackingStoreBuffered
                                                           defer:NO];
        this->window = window;
        [window setCollectionBehavior: NSWindowCollectionBehaviorFullScreenPrimary | NSWindowCollectionBehaviorManaged];
        [window setAcceptsMouseMovedEvents:YES];
        [window setRestorable:NO];
        [window setReleasedWhenClosed: NO];
        
        // Create view
        CustomView* view = [[CustomView alloc] initWithCallbacks:callbacks];
        this->view = view;
        [window setContentView:view];
        [window setDelegate:view];
        [window makeFirstResponder:view];
        
        removeTitleButtonsClipping(window);
        
        // Initial properties
        [this setPosition:0.0 y:0.0];
    }];
    return this;
}

- (WindowHandleType) getType {
    return NS;
}

- (int64_t) getHandle1 {
    return (int64_t) window;
}

- (int64_t) getHandle2 {
    return 0;
}

- (void) requestClose {
    [ThreadUtilities performOnMainThread:YES block:^{
        NSWindow* __attribute__((objc_precise_lifetime)) closingWindow = window;
        if (closingWindow && [view windowShouldClose:closingWindow]) {
            [closingWindow close];
        }
    }];
}

- (void) setVisibility:(BOOL)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if(value) [window orderFrontRegardless];
        else [window orderOut:nil];
    }];
}

- (void) setTitle:(KTString * _Nonnull)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        NSString* string = [value toNSString];
        [window setTitle:string];
        [window setMiniwindowTitle:string];
    }];
}

- (void) setPosition:(float)x y:(float)y {
    [ThreadUtilities performOnMainThread:YES block:^{
        NSScreen* primaryScreen = NSScreen.screens.firstObject;
        if (!window || !primaryScreen) return;

        CGFloat top = NSMaxY(primaryScreen.frame) - primaryScreen.safeAreaInsets.top;
        CGFloat frameY = top - y - NSHeight(window.frame);
        [window setFrameOrigin:NSMakePoint(x, frameY)];
    }];
}

- (void) setSize:(float)width height:(float)height {
    [ThreadUtilities performOnMainThread:YES block:^{
        NSSize minSize = window.contentMinSize;
        NSSize maxSize = window.contentMaxSize;
        NSSize size = NSMakeSize(
            fmin(fmax(width, minSize.width), maxSize.width),
            fmin(fmax(height, minSize.height), maxSize.height)
        );

        NSRect frame = [window frameRectForContentRect:NSMakeRect(0, 0, size.width, size.height)];
        frame.origin = NSMakePoint(
            NSMinX(window.frame),
            NSMaxY(window.frame) - NSHeight(frame));
        [window setFrame:frame
                 display:YES
                 animate:YES];
    }];
}

- (void) requestFocus {
    [ThreadUtilities performOnMainThread:YES block:^{
        if (window == nil) return;

        if (@available(macOS 14.0, *)) [NSApp activate];
        else [NSApp activateIgnoringOtherApps:YES];

        [window makeKeyAndOrderFront:nil];
    }];
}

- (void) setMinSize:(float)width height:(float)height {
    [ThreadUtilities performOnMainThread:YES block:^{
        [window setContentMinSize:NSMakeSize(width, height)];
    }];
}

- (void) setMaxSize:(float)width height:(float)height {
    [ThreadUtilities performOnMainThread:YES block:^{
        [window setContentMaxSize:NSMakeSize(width, height)];
    }];
}

- (void) setCursor:(Cursor)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if (view == nil) return;
        view->cursor = cursorForType(value);
        [window invalidateCursorRectsForView:view];
    }];
}

- (KTString* _Nonnull) getDisplayId {
    __block KTString* result;
    [ThreadUtilities performOnMainThread:YES block:^{
        result = displayIdForScreen(window.screen ?: NSScreen.screens.firstObject);
    }];
    return result;
}

- (void) setMinimizable:(BOOL)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if(value) window.styleMask |= NSWindowStyleMaskMiniaturizable;
        else      window.styleMask &= ~NSWindowStyleMaskMiniaturizable;
    }];
}

- (void) setMaximizable:(BOOL)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if(value) [window setCollectionBehavior: NSWindowCollectionBehaviorFullScreenPrimary | NSWindowCollectionBehaviorManaged];
        else      [window setCollectionBehavior: 0];
    }];
}

- (void) setCloseable:(BOOL)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if(value) window.styleMask |= NSWindowStyleMaskClosable;
        else      window.styleMask &= ~NSWindowStyleMaskClosable;
    }];
}

- (void) setResizable:(BOOL)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if(value) window.styleMask |= NSWindowStyleMaskResizable;
        else      window.styleMask &= ~NSWindowStyleMaskResizable;
    }];
}

- (float) getDpi {
    __block double scale;
    [ThreadUtilities performOnMainThread:YES block:^{
        scale = [window backingScaleFactor];
    }];
    return scale;
}

- (void) setEnabled:(BOOL)value {
    [ThreadUtilities performOnMainThread:YES block:^{
        if (view != nil) view->disabled = !value;
    }];
}

@end
