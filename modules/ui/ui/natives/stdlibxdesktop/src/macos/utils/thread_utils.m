#import "thread_utils.h"

@implementation ThreadUtilities

+ (void)invokeBlock:(void (^)(void))block {
    block();
}

+ (void)invokeBlockCopy:(void (^)(void))blockCopy {
    blockCopy();
    Block_release((__bridge const void*) blockCopy);
}

+ (void)performOnMainThread:(BOOL)wait block:(void (^)(void))block {
    if (![NSThread isMainThread]){
        [self performSelectorOnMainThread: wait == YES ? @selector(invokeBlock:) : @selector(invokeBlockCopy:)
                               withObject: wait == YES ? block : (__bridge void (^)(void)) Block_copy((__bridge const void*) block)
                            waitUntilDone: wait];
    } else block();
}
@end
