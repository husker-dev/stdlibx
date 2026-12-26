#include "macos_gl.h"

static CGLError createCGLContext(const CGLPixelFormatAttribute* attributes,
                                 CGLContextObj shareWith,
                                 CGLContextObj* context) {
    CGLPixelFormatObj pixelFormat = NULL;
    GLint count = 0;
    CGLError err = CGLChoosePixelFormat(attributes, &pixelFormat, &count);
    if (err != kCGLNoError)
        return err;
    if (!pixelFormat)
        return kCGLBadPixelFormat;

    err = CGLCreateContext(pixelFormat, shareWith, context);
    CGLReleasePixelFormat(pixelFormat);
    return err;
}

static GlContextDescription* getContextCreateResult(CGLContextObj context, int64_t nsHandle) {
    if(context == NULL)
        return NULL;
    
    CGLContextObj current = CGLGetCurrentContext();
    CGLSetCurrentContext(context);
    
    GLint profileMask = 0, major = 0, minor = 0, flags = 0;
    const char* version = (const char*) glGetString(GL_VERSION);
    if (version && sscanf(version, "%d.%d", &major, &minor) == 2) {
        if (major >= 3)
            glGetIntegerv(GL_CONTEXT_FLAGS, &flags);
        if (major > 3 || (major == 3 && minor >= 2))
            glGetIntegerv(GL_CONTEXT_PROFILE_MASK, &profileMask);
    }

    int32_t profile = profileMask & GL_CONTEXT_CORE_PROFILE_BIT ? GLProfile_CORE : GLProfile_COMPATIBILITY;
    bool debug = (flags & GL_CONTEXT_FLAG_DEBUG_BIT) != 0;
    
    KTLongArray* handles = [[KTLongArray alloc] initWithElements:(int64_t[2]){ (int64_t) context, nsHandle}
                                                          length:2];
    GlContextDescription* result = [[GlContextDescription alloc] initWithError:NULL
                                                                          type:GlContextType_CGL
                                                                       handles:handles
                                                                  majorVersion:major
                                                                  minorVersion:minor
                                                                       profile:profile
                                                                         debug:debug];
    CGLSetCurrentContext(current);
    return result;
}

static GlContextDescription* describeCreatedContext(CGLContextObj context, int64_t nsHandle,
                                                      int32_t majorVersion, int32_t minorVersion) {
    GlContextDescription* result = getContextCreateResult(context, nsHandle);
    if (majorVersion == -1 || result.majorVersion > majorVersion ||
        (result.majorVersion == majorVersion && result.minorVersion >= minorVersion))
        return result;

    [NativeKt contextClose:(int64_t) context handle2:nsHandle handle3:0 handle4:0];
    return createErrorWithMessage("The requested OpenGL version is unavailable");
}

@implementation NativeKt (graphics_gl)

+ (KTArray<GlDevice*>* _Nonnull) getDevices {
    CGLRendererInfoObj renderers = NULL;
    GLint count = 0;
    if (CGLQueryRendererInfo(0xffffffffu, &renderers, &count) != kCGLNoError)
        return [[KTArray alloc] initWithCapacity:0];
    
    KTArray* result = [[KTArray alloc] initWithCapacity:count];
    NSArray<id<MTLDevice>>* metal_devices = MTLCopyAllDevices();
    
    for (GLint i = 0; i < count; ++i) {
        GLint renderer = 0, low = 0, high = 0;
        if (CGLDescribeRenderer(renderers, i, kCGLRPRendererID, &renderer))
            continue;
        
        uint64_t registry = 0;
        if (!CGLDescribeRenderer(renderers, i, kCGLRPRegistryIDLow, &low) &&
            !CGLDescribeRenderer(renderers, i, kCGLRPRegistryIDHigh, &high)
        ) registry = ((uint64_t) high << 32) | (uint32_t) low;
        
        for (id<MTLDevice> gpu in metal_devices) {
            if (!registry || gpu.registryID != registry)
                continue;
            
            GlDevice* gl_device = [[GlDevice alloc] initWithName:[[KTString alloc] initWithNSString:gpu.name]
                                                          handle:renderer];
            [result addObject:gl_device];
            break;
        }
    }
    CGLDestroyRendererInfo(renderers);
    return result;
}

+ (GlContextDescription* _Nonnull) createContextInWindow:(int64_t)windowHandle1
                                           windowHandle2:(int64_t)windowHandle2
                                            deviceHandle:(int64_t)deviceHandle
                                               shareWith:(int64_t)shareWith
                                                 profile:(int32_t)profile
                                            majorVersion:(int32_t)majorVersion
                                            minorVersion:(int32_t)minorVersion
                                                   debug:(BOOL)debug
                                                    msaa:(int32_t)msaa
                                         doubleBuffering:(BOOL)doubleBuffering
                                                 redBits:(int32_t)redBits
                                               greenBits:(int32_t)greenBits
                                                blueBits:(int32_t)blueBits
                                               alphaBits:(int32_t)alphaBits
                                               depthBits:(int32_t)depthBits
                                             stencilBits:(int32_t)stencilBits
                                            transparency:(BOOL)transparency
{
    if (transparency && alphaBits <= 0)
        return createError(kCGLBadPixelFormat);

    CGLPixelFormatAttribute EMPTY = kCGLPFAAccelerated;
    CGLPixelFormatAttribute attributes[] = {
        kCGLPFAAccelerated,
        
        doubleBuffering ? kCGLPFADoubleBuffer : EMPTY,
        
        deviceHandle ? kCGLPFAAllowOfflineRenderers : EMPTY,
        deviceHandle ? kCGLPFARendererID : EMPTY,
        deviceHandle ? (CGLPixelFormatAttribute) deviceHandle : EMPTY,

        kCGLPFAColorSize,   (CGLPixelFormatAttribute) (redBits + greenBits + blueBits),
        kCGLPFAAlphaSize,   (CGLPixelFormatAttribute) alphaBits,
        kCGLPFADepthSize,   (CGLPixelFormatAttribute) depthBits,
        kCGLPFAStencilSize, (CGLPixelFormatAttribute) stencilBits,

        kCGLPFASampleBuffers, (CGLPixelFormatAttribute) msaa > 1,
        kCGLPFASamples,       (CGLPixelFormatAttribute) msaa,

        kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute) (profile == GLProfile_CORE
            ? ((majorVersion >= 4 || majorVersion == -1) ? kCGLOGLPVersion_GL4_Core : kCGLOGLPVersion_GL3_Core)
            : kCGLOGLPVersion_Legacy
        ),
        (CGLPixelFormatAttribute) 0
    };
    
    CGLContextObj context = NULL;
    CGLError err = createCGLContext(attributes, (CGLContextObj) shareWith, &context);
    if (err != kCGLNoError)
        return createError(err);
    
    GLint dim[2] = { 1, 1 };
    CGLSetParameter(context, kCGLCPSurfaceBackingSize, dim);
    CGLEnable(context, kCGLCESurfaceBackingSize);
    
    if (transparency) {
        GLint opaque = 0;
        err = CGLSetParameter(context, kCGLCPSurfaceOpacity, &opaque);
        if (err != kCGLNoError) {
            CGLReleaseContext(context);
            return createError(err);
        }
    }

    // Bind to window
    __block NSOpenGLContext* nsgl;
    
    [ThreadUtilities performOnMainThread:YES block:^{
        NSWindow* window = (__bridge NSWindow*)(void*) windowHandle1;
        NSView* view = [window contentView];

        nsgl = [[NSOpenGLContext alloc] initWithCGLContextObj:context];
        [nsgl setView:view];
    }];
    
    if (!nsgl) {
        CGLReleaseContext(context);
        return createError(kCGLBadDrawable);
    }

    int64_t nsHandle = (int64_t)(__bridge_retained void*) nsgl;
    return describeCreatedContext(context, nsHandle, majorVersion, minorVersion);
}

+ (GlContextDescription* _Nonnull) createContext:(int64_t)shareWith
                                    deviceHandle:(int64_t)deviceHandle
                                         profile:(int32_t)profile
                                    majorVersion:(int32_t)majorVersion
                                    minorVersion:(int32_t)minorVersion
                                           debug:(BOOL)debug
{
    CGLPixelFormatAttribute EMPTY = kCGLPFAAccelerated;
    CGLPixelFormatAttribute attributes[] = {
        kCGLPFAAccelerated,
        
        deviceHandle ? kCGLPFAAllowOfflineRenderers : EMPTY,
        deviceHandle ? kCGLPFARendererID : EMPTY,
        deviceHandle ? (CGLPixelFormatAttribute) deviceHandle : EMPTY,

        kCGLPFAColorSize,   (CGLPixelFormatAttribute) 24,
        kCGLPFAAlphaSize,   (CGLPixelFormatAttribute) 8,
        kCGLPFADepthSize,   (CGLPixelFormatAttribute) 24,
        kCGLPFAStencilSize, (CGLPixelFormatAttribute) 8,

        kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute) (profile == GLProfile_CORE
            ? ((majorVersion >= 4 || majorVersion == -1) ? kCGLOGLPVersion_GL4_Core : kCGLOGLPVersion_GL3_Core)
            : kCGLOGLPVersion_Legacy
        ),
        (CGLPixelFormatAttribute) 0
    };
    
    CGLContextObj context = NULL;
    CGLError err = createCGLContext(attributes, (CGLContextObj) shareWith, &context);
    if (err != kCGLNoError)
        return createError(err);
    
    return describeCreatedContext(context, 0, majorVersion, minorVersion);
}

+ (void)contextClear {
    CGLSetCurrentContext(NULL);
}

+ (void)contextMakeCurrent:(int64_t)handle1
                   handle2:(int64_t)handle2
                   handle3:(int64_t)handle3
                   handle4:(int64_t)handle4 {
    CGLSetCurrentContext((CGLContextObj) handle1);
}

+ (GlContextDescription* _Nullable)contextGetCurrent {
    return getContextCreateResult(CGLGetCurrentContext(), 0);
}

+ (void)contextClose:(int64_t)handle1
             handle2:(int64_t)handle2
             handle3:(int64_t)handle3
             handle4:(int64_t)handle4 {
    CGLContextObj context = (CGLContextObj) handle1;
    if (CGLGetCurrentContext() == context)
        CGLSetCurrentContext(NULL);

    if (handle2) {
        [ThreadUtilities performOnMainThread:YES block:^{
            NSOpenGLContext* nsgl = (__bridge_transfer NSOpenGLContext*)(void*) handle2;
            [nsgl clearDrawable];
        }];
    }

    CGLReleaseContext(context);
}

+ (void)swapBuffers:(int64_t)handle1
            handle2:(int64_t)handle2
            handle3:(int64_t)handle3
            handle4:(int64_t)handle4 {
    NSOpenGLContext* nsgl = (__bridge NSOpenGLContext*)(void*) handle2;
    [nsgl flushBuffer];
}

+ (void)setSwapInterval:(int64_t)handle1
                handle2:(int64_t)handle2
                handle3:(int64_t)handle3
                handle4:(int64_t)handle4
               interval:(int32_t)interval {
    NSOpenGLContext* nsgl = (__bridge NSOpenGLContext*)(void*) handle2;
    [nsgl setValues:&interval forParameter:NSOpenGLContextParameterSwapInterval];
}

+ (void)setBackingSize:(int64_t)handle1
               handle2:(int64_t)handle2
               handle3:(int64_t)handle3
               handle4:(int64_t)handle4
                 width:(int32_t)width
                height:(int32_t)height {
    CGLContextObj context = (CGLContextObj) handle1;
    GLint dim[2] = { width, height };
    CGLSetParameter(context, kCGLCPSurfaceBackingSize, dim);
}

@end
