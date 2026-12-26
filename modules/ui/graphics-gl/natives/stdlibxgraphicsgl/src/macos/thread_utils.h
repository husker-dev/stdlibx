#import <Cocoa/Cocoa.h>

__attribute__((objc_runtime_name("Stdlibxgraphicsgl_ThreadUtilities")))
@interface ThreadUtilities : NSObject { }
+ (void)performOnMainThread:(BOOL)wait block:(void (^)(void))block;
@end
