#pragma once

#define GL_SILENCE_DEPRECATION
#define GL_CONTEXT_FLAG_DEBUG_BIT 0x00000002

#import "thread_utils.h"
#import "../common.h"

#import <nativekt.h>

#import <OpenGL/OpenGL.h>
#import <OpenGL/gl3.h>
#import <Metal/Metal.h>
#import <stdio.h>

static GlContextDescription* createErrorWithMessage(const char* text) {
    KTString* kstring = [[KTString alloc] initWithBytes:text
                                                  size:strlen(text)
                                              makeCopy:true];
    return [[GlContextDescription alloc] initWithError:kstring
                                                  type:GlContextType_CGL
                                               handles:NULL
                                          majorVersion:0
                                          minorVersion:0
                                               profile:GLProfile_CORE
                                                 debug:false];
}

static GlContextDescription* createError(CGLError error){
    const char* text = "Unknown CGL error";
    if (error == kCGLBadAttribute)          text = "Invalid pixel format attribute (kCGLBadAttribute)";
    else if (error == kCGLBadProperty)      text = "Invalid renderer property (kCGLBadProperty)";
    else if (error == kCGLBadPixelFormat)   text = "Invalid pixel format (kCGLBadPixelFormat)";
    else if (error == kCGLBadRendererInfo)  text = "Invalid renderer info (kCGLBadRendererInfo)";
    else if (error == kCGLBadDrawable)      text = "Invalid drawable (kCGLBadDrawable)";
    else if (error == kCGLBadDisplay)       text = "Invalid graphics device (kCGLBadDisplay)";
    else if (error == kCGLBadState)         text = "Invalid context state (kCGLBadState)";
    else if (error == kCGLBadValue)         text = "Invalid numerical value (kCGLBadValue)";
    else if (error == kCGLBadMatch)         text = "Invalid share context (kCGLBadMatch)";
    else if (error == kCGLBadEnumeration)   text = "Invalid enumerant (kCGLBadEnumeration)";
    else if (error == kCGLBadOffScreen)     text = "Invalid offscreen drawable (kCGLBadOffScreen)";
    else if (error == kCGLBadFullScreen)    text = "Invalid fullscreen drawable (kCGLBadFullScreen)";
    else if (error == kCGLBadWindow)        text = "Invalid window (kCGLBadWindow)";
    else if (error == kCGLBadAddress)       text = "Invalid pointer (kCGLBadAddress)";
    else if (error == kCGLBadCodeModule)    text = "Invalid code module (kCGLBadCodeModule)";
    else if (error == kCGLBadAlloc)         text = "Invalid memory allocation (kCGLBadAlloc)";
    else if (error == kCGLBadConnection)    text = "Invalid CoreGraphics connection (kCGLBadConnection)";

    return createErrorWithMessage(text);
}