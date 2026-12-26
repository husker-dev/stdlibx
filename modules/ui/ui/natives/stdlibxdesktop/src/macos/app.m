#include "macos_desktop.h"

@implementation CustomAppDelegate
-(BOOL) applicationSupportsSecureRestorableState:(NSApplication*)app{
    return YES;
}
@end