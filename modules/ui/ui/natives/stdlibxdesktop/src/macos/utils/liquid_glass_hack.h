#import <Foundation/Foundation.h>

#import <dlfcn.h>
#import <stdbool.h>
#import <stdint.h>
#import <string.h>

// Hack to enable liquid glass for JDK builds linked with the old SDK
static void enableLiquidGlass(void) {
    
    // Skip apps linked against macOS SDK 26 or newer
    typedef uint32_t (*GetSDKVersion)(void);
    GetSDKVersion getSDKVersion = dlsym(RTLD_DEFAULT, "dyld_get_program_sdk_version");
    if (!getSDKVersion)
        return;

    uint32_t sdkVersion = getSDKVersion();
    if (!sdkVersion || sdkVersion >= (26u << 16))
        return;

    // Enable Liquid Glass
    [NSUserDefaults.standardUserDefaults registerDefaults:@{
        @"com.apple.SwiftUI.IgnoreSolariumLinkedOnCheck": @YES
    }];

#if defined(__arm64__) && !defined(__arm64e__)
    if (@available(macOS 27.0, *)) {
        
        // Swift Runtime
        typedef struct {
            const char *name;
            void (*freeName)(const char *);
            bool isStrong;
            bool isVar;
        } Field;

        typedef const void *Type;
        typedef Type __attribute__((swiftcall)) (*Lookup)(const char *, size_t, const void *, const void *);
        typedef intptr_t __attribute__((swiftcall)) (*Count)(Type);
        typedef intptr_t __attribute__((swiftcall)) (*Offset)(Type, intptr_t);
        typedef Type __attribute__((swiftcall)) (*Child)(Type, intptr_t, Field *);

        Lookup lookup = dlsym(RTLD_DEFAULT, "swift_getTypeByMangledNameInContext");
        Count count = dlsym(RTLD_DEFAULT, "swift_reflectionMirror_recursiveCount");
        Offset offset = dlsym(RTLD_DEFAULT, "swift_reflectionMirror_recursiveChildOffset");
        Child child = dlsym(RTLD_DEFAULT, "swift_reflectionMirror_recursiveChildMetadata");
        if (!lookup || !count || !offset || !child) return;

        Type version = dlsym(RTLD_DEFAULT, "$s7SwiftUI9SemanticsVN");
        Type forced = dlsym(RTLD_DEFAULT, "$s7SwiftUI9SemanticsV6ForcedVN");
        Type uint32 = dlsym(RTLD_DEFAULT, "$ss6UInt32VN");
        
        const char *name = "7SwiftUI9SemanticsVSg";
        Type optional = lookup(name, strlen(name), NULL, NULL);
        if (!version || !forced || !uint32 || !optional) return;

        // Check size, stride, alignment and POD
        const struct {
            Type type;
            size_t size, stride;
        } layouts[] = {
            {version, 4, 4},
            {optional, 5, 8},
            {forced, 13, 16}
        };

        for (size_t i = 0; i < sizeof(layouts) / sizeof(layouts[0]); i++) {
            // Swift value witness table
            const struct {
                void *functions[8];
                size_t size, stride;
                uint32_t flags;
            } *table;
            memcpy(&table, (const char *)layouts[i].type - sizeof(table), sizeof(table));
            if (!table || table->size != layouts[i].size ||
                table->stride != layouts[i].stride ||
                (table->flags & 0xFF) != 3 || (table->flags & 0x10000)) return;
        }

        // Check stored properties
        if (count(version) != 1 || count(forced) != 2) return;

        const struct {
            Type owner;
            intptr_t index;
            const char *name;
            Type type;
            intptr_t offset;
        } fields[] = {
            {version, 0, "value", uint32, 0},
            {forced, 0, "sdk", optional, 0},
            {forced, 1, "deploymentTarget", optional, 8}
        };

        for (size_t i = 0; i < sizeof(fields) / sizeof(fields[0]); i++) {
            Field field = {0};
            Type type = child(fields[i].owner, fields[i].index, &field);
            bool valid = type == fields[i].type && field.name && field.isVar &&
                strcmp(field.name, fields[i].name) == 0 &&
                offset(fields[i].owner, fields[i].index) == fields[i].offset;
            if (field.freeName) field.freeName(field.name);
            if (!valid) return;
        }

        // Force SwiftUI 7 semantics
        typedef uint32_t __attribute__((swiftcall)) (*Version)(void);
        typedef bool __attribute__((swiftcall)) (*Linked)(uint32_t);
        typedef void __attribute__((swiftcall)) (*SetForced)(const void *);

        Version v7 = dlsym(RTLD_DEFAULT, "$s7SwiftUI9SemanticsV2v7ACvgZ");
        Linked linked = dlsym(RTLD_DEFAULT, "$s7SwiftUI17isLinkedOnOrAfterySbAA9SemanticsVF");
        SetForced setForced = dlsym(RTLD_DEFAULT, "$s7SwiftUI9SemanticsV6forcedAC6ForcedVvsZ");
        if (!v7 || !linked || !setForced) return;

        uint32_t sdk = v7();
        if (linked(sdk)) return;

        // sdk: .v7, deploymentTarget: nil
        const uint32_t value[] = {sdk, 0, 0, 1};
        setForced(value);
    }
#endif
}

// Removes title buttons clipping (for liquid glass animation)
static void removeTitleButtonsClipping(NSWindow* window) {
    if (@available(macOS 14.0, *)) {
        const NSWindowButton types[] = {
            NSWindowCloseButton,
            NSWindowMiniaturizeButton,
            NSWindowZoomButton
        };

        for (NSUInteger i = 0; i < sizeof(types) / sizeof(types[0]); i++) {
            NSButton* button = [window standardWindowButton:types[i]];
            button.clipsToBounds = NO;
            button.superview.clipsToBounds = NO;
            button.superview.superview.clipsToBounds = NO;
        }
    }
}
