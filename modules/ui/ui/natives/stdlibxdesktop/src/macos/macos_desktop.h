#pragma once


#import "../common.h"
#import "utils/thread_utils.h"
#import "utils/liquid_glass_hack.h"

#import <nativekt.h>

#import <stdio.h>
#import <math.h>
#import <stdint.h>
#import <string.h>

#import <Cocoa/Cocoa.h>
#import <Carbon/Carbon.h>
#import <IOKit/hidsystem/IOLLEvent.h>
#import <AppKit/AppKit.h>

typedef struct {
    int32_t id, deviceId, type;
    NSPoint position;
    float pressure, tiltX, tiltY, twist, distance;
} PointerSample;

// ===========

// CustomAppDelegate
__attribute__((objc_runtime_name("Stdlibxwindow_CustomAppDelegate")))
@interface CustomAppDelegate : NSObject <NSApplicationDelegate>
@end

// TabletTool
__attribute__((objc_runtime_name("Stdlibxwindow_TabletTool")))
@interface TabletTool : NSObject {
@public
    PointerSample sample;
}
@end

// ClickPress
__attribute__((objc_runtime_name("Stdlibxwindow_ClickPress")))
@interface ClickPress : NSObject {
    NSPoint start;
    CGFloat tolerance;
}
- (instancetype)initAt:(NSPoint)position;
- (BOOL)contains:(NSPoint)position;
- (BOOL)matchesTap:(NSValue*)previous at:(NSPoint)position;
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
    NSMutableDictionary<NSNumber*, TabletTool*>* tabletTools;
    NSMutableDictionary<NSNumber*, ClickPress*>* presses;
}
@property (nonatomic, strong) CallbackContainer* _Nullable callbacks;

- (instancetype) initWithCallbacks:(CallbackContainer* _Nonnull)callbacks;

- (int32_t) getModifierKeys;

- (void) sendPointer:(PointerSample)p
            callback:(OnPointerCallback*)callback;

- (void) sendButton:(int32_t)button
            pointer:(PointerSample)p
             clicks:(int32_t)clicks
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

// ===========

static KTString* displayIdForScreen(NSScreen* screen) {
    NSNumber* number = screen.deviceDescription[@"NSScreenNumber"];
    return [[KTString alloc] initWithNSString:number.stringValue ?: @""];
}

static NSNumber* pressKey(int32_t pointerId, int32_t button) {
    return @(((uint64_t)(uint32_t)pointerId << 32) | (uint32_t)button);
}

static int32_t translateKey(int key) {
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
