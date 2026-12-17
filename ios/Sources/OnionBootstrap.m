#import <Foundation/Foundation.h>

@interface OnionGramBootstrapper : NSObject
+ (void)installTweak;
@end

@interface OnionGramLoader : NSObject
@end

@implementation OnionGramLoader
+ (void)load {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        dispatch_async(dispatch_get_main_queue(), ^{
            Class cls = NSClassFromString(@"OnionGramBootstrapper");
            if (cls && [cls respondsToSelector:@selector(installTweak)]) {
                [cls performSelector:@selector(installTweak)];
            }
        });
    });
}
@end
