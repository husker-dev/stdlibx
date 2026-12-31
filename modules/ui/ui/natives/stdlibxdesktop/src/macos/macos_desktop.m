#include "macos_desktop.h"

// ========================

@implementation NativeKt (window)

+ (void) initApplication {
    [ThreadUtilities performOnMainThread:YES block:^{
        enableLiquidGlass();
        
        BOOL initialize = NSApp == nil;

        [NSApplication sharedApplication];
        [NSApp setActivationPolicy:NSApplicationActivationPolicyRegular];

        if (![NSApp delegate]) {
            static CustomAppDelegate* appDelegate;
            if (appDelegate == nil)
                appDelegate = [[CustomAppDelegate alloc] init];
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

+ (WindowHandleType) getWindowType {
    return WindowHandleType_NS;
}

+ (BOOL) pollMessage {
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
    return YES;
}

+ (BOOL) waitMessage:(int32_t)timeoutMs {
    __block BOOL running = YES;
    [ThreadUtilities performOnMainThread:YES block:^{
        NSDate* date = timeoutMs == -1 ? [NSDate distantFuture] :
            [NSDate dateWithTimeIntervalSinceNow:timeoutMs / 1000.0];
        NSEvent* event = [NSApp nextEventMatchingMask:NSEventMaskAny
                                            untilDate:date
                                               inMode:NSDefaultRunLoopMode
                                              dequeue:YES];
        if (event == nil) return;

        [NSApp sendEvent:event];
        running = [self pollMessage];
    }];
    return running;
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
    __coreCursorType = type;
    return self;
}
@end

static NSCursor* coreCursor(int64_t type) {
    return [[CoreCursor alloc] initWithCoreCursorType:type];
}

static NSCursor* cursorForType(int32_t type) {
    switch (type) {
        case Cursor_NULL: {
            NSImage* image = [[NSImage alloc] initWithSize:NSMakeSize(1, 1)];
            return [[NSCursor alloc] initWithImage:image
                                           hotSpot:NSZeroPoint];
        }
        case Cursor_DEFAULT:        return NSCursor.arrowCursor;
        case Cursor_CONTEXT_MENU:   return NSCursor.contextualMenuCursor;
        case Cursor_POINTER:        return NSCursor.pointingHandCursor;
        case Cursor_TEXT:           return NSCursor.IBeamCursor;
        case Cursor_VERTICAL_TEXT:  return NSCursor.IBeamCursorForVerticalLayout;
        case Cursor_CELL:
        case Cursor_CROSSHAIR:      return NSCursor.crosshairCursor;
        case Cursor_ALIAS:          return NSCursor.dragLinkCursor;
        case Cursor_COPY:           return NSCursor.dragCopyCursor;
        case Cursor_GRAB:           return NSCursor.openHandCursor;
        case Cursor_GRABBING:       return NSCursor.closedHandCursor;
        case Cursor_NO_DROP:
        case Cursor_NOT_ALLOWED:    return NSCursor.operationNotAllowedCursor;

        case Cursor_WAIT:
        case Cursor_PROGRESS:       return coreCursor(4);
        case Cursor_HELP:           return coreCursor(40);
        case Cursor_MOVE:
        case Cursor_SCROLL_ALL:     return coreCursor(39);
        case Cursor_ZOOM_IN:
            if (@available(macOS 15.0, *)) return NSCursor.zoomInCursor;
            return NSCursor.arrowCursor;
        case Cursor_ZOOM_OUT:
            if (@available(macOS 15.0, *)) return NSCursor.zoomOutCursor;
            return NSCursor.arrowCursor;

        case Cursor_COLUMN_SIZE:
        case Cursor_EW_RESIZE:
            if (@available(macOS 15.0, *)) return NSCursor.columnResizeCursor;
            return NSCursor.resizeLeftRightCursor;
        case Cursor_ROW_SIZE:
        case Cursor_NS_RESIZE:
            if (@available(macOS 15.0, *)) return NSCursor.rowResizeCursor;
            return NSCursor.resizeUpDownCursor;

        case Cursor_W_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionLeft
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(38);
        case Cursor_E_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionRight
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(27);
        case Cursor_N_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTop
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(31);
        case Cursor_S_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionBottom
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(36);

        case Cursor_NESW_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopRight
                                                  inDirections:NSCursorFrameResizeDirectionsAll];
            }
            return coreCursor(30);
        case Cursor_NWSE_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopLeft
                                                  inDirections:NSCursorFrameResizeDirectionsAll];
            }
            return coreCursor(34);

        case Cursor_NW_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopLeft
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(33);
        case Cursor_NE_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionTopRight
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(29);
        case Cursor_SW_RESIZE:
            if (@available(macOS 15.0, *)) {
                return [NSCursor frameResizeCursorFromPosition:NSCursorFrameResizePositionBottomLeft
                                                  inDirections:NSCursorFrameResizeDirectionsOutward];
            }
            return coreCursor(37);
        case Cursor_SE_RESIZE:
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

- (KTLongArray*) getHandles {
    return [[KTLongArray alloc] initWithElements:(int64_t[2]){ (int64_t) window, 0 }
                                          length:2
                                        makeCopy:YES];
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

- (void) setCursor:(int32_t)value {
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
        if (view != nil)
            view->disabled = !value;
    }];
}

@end
