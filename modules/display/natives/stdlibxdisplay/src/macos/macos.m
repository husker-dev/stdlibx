#import <nativekt.h>
#import "macos_utils.h"

#import <stdio.h>
#import <math.h>
#import <stdint.h>
#import <string.h>

#import <Foundation/Foundation.h>
#import <AppKit/AppKit.h>


typedef CFTypeRef IOAVServiceRef;
extern IOAVServiceRef IOAVServiceCreateWithService(CFAllocatorRef allocator, io_service_t service);
extern IOReturn IOAVServiceCopyEDID(IOAVServiceRef service, CFDataRef* edidData);

static CGDirectDisplayID getDisplayID(NSScreen* screen){
    NSDictionary *description = [screen deviceDescription];
    return (CGDirectDisplayID)[[description objectForKey:@"NSScreenNumber"] unsignedIntValue];
}

static int32_t getDisplayBitsPerPixel(CGDisplayModeRef mode){
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
    CFStringRef pixelEncoding = CGDisplayModeCopyPixelEncoding(mode);
#pragma clang diagnostic pop
    
    if (pixelEncoding != NULL) {
        NSString *encoding = CFBridgingRelease(pixelEncoding);
        
        if ([encoding isEqualToString:@kIO30BitDirectPixels])     return 30; // 10-bit RGB
        else if ([encoding isEqualToString:@IO32BitDirectPixels]) return 24; // 8-bit RGB
        else if ([encoding isEqualToString:@IO16BitDirectPixels]) return 15; // 5-bit RGB
        else if ([encoding isEqualToString:@IO8BitIndexedPixels]) return 8;
    }
    return 0;
}

// =============

static KTDoubleArray* _Nonnull createInfoFromNSScreen(NSScreen* screen) {
    CGDirectDisplayID displayId = getDisplayID(screen);
    
    CFArrayRef modes = CGDisplayCopyAllDisplayModes(displayId, (__bridge CFDictionaryRef) @{
        (__bridge id) kCGDisplayShowDuplicateLowResolutionModes : @YES
    });
    int32_t modes_count = modes == nil ? 0 : (int32_t) CFArrayGetCount(modes);
    int32_t valid_modes_count = 0;
    for(int32_t i = 0; i < modes_count; i++) {
        CGDisplayModeRef mode = (CGDisplayModeRef) CFArrayGetValueAtIndex(modes, i);
        if(CGDisplayModeGetPixelWidth(mode) == CGDisplayModeGetWidth(mode) &&
           CGDisplayModeGetPixelHeight(mode) == CGDisplayModeGetHeight(mode)
        ) valid_modes_count++;
    }
    
    const int32_t data_length = 12 + valid_modes_count * 4;
    double* data = calloc(data_length, sizeof(double));

    // bounds
    const NSRect bounds = screen.frame;
    data[0] = NSMinX(bounds);
    data[1] = NSMaxY(NSScreen.screens.firstObject.frame) - NSMaxY(bounds);
    data[2] = NSWidth(bounds);
    data[3] = NSHeight(bounds);

    // dpi
    data[4] = screen.backingScaleFactor;

    // frequency
    data[5] = screen.maximumFramesPerSecond;

    // bits
    data[6] = NSBitsPerPixelFromDepth(screen.depth);

    // current mode
    CGDisplayModeRef mode = CGDisplayCopyDisplayMode(displayId);
    data[7] = CGDisplayModeGetPixelWidth(mode);
    data[8] = CGDisplayModeGetPixelHeight(mode);
    data[9] = getDisplayBitsPerPixel(mode);
    data[10] = CGDisplayModeGetRefreshRate(mode);
    CGDisplayModeRelease(mode);

    // modes
    data[11] = valid_modes_count;
    for(int32_t i = 0, r = 0; i < modes_count; i++){
        CGDisplayModeRef mode = (CGDisplayModeRef) CFArrayGetValueAtIndex(modes, i);
        if(CGDisplayModeGetPixelWidth(mode) != CGDisplayModeGetWidth(mode) ||
           CGDisplayModeGetPixelHeight(mode) != CGDisplayModeGetHeight(mode)
        ) continue;
        data[12 + 4*r  ] = (double) CGDisplayModeGetWidth(mode);
        data[12 + 4*r+1] = (double) CGDisplayModeGetHeight(mode);
        data[12 + 4*r+2] = (double) getDisplayBitsPerPixel(mode);
        data[12 + 4*r+3] = (double) CGDisplayModeGetRefreshRate(mode);
        r++;
    }
    
    if(modes != nil) CFRelease(modes);
    return [[KTDoubleArray alloc] initWithElements:data length:data_length makeCopy:NO];
}

static KTByteArray* _Nullable createEdidFromNSScreen(NSScreen* screen) {
    CGDirectDisplayID displayId = getDisplayID(screen);

    if(CGDisplayIsBuiltin(displayId)){
        // Emulate EDID for built-in display

        uint8_t* edid = calloc(128, 1);
        if (edid == NULL) return nil;

        // Fixed header pattern
        edid[1] = 0xFF;
        edid[2] = 0xFF;
        edid[3] = 0xFF;
        edid[4] = 0xFF;
        edid[5] = 0xFF;
        edid[6] = 0xFF;

        // Manufacturer ID
        uint32_t manufacturer = CGDisplayVendorNumber(displayId);
        edid[9] = manufacturer;
        edid[8] = manufacturer >> 8;

        // Product ID
        uint32_t modelNumber = CGDisplayModelNumber(displayId);
        if (modelNumber > UINT16_MAX) {
            free(edid);
            return nil;
        }
        edid[10] = modelNumber;
        edid[11] = modelNumber >> 8;

        // Serial number
        uint32_t serialNumber = CGDisplaySerialNumber(displayId);
        edid[12] = serialNumber;
        edid[13] = serialNumber >> 8;
        edid[14] = serialNumber >> 16;
        edid[15] = serialNumber >> 24;

        // EDID version
        edid[18] = 1;
        edid[19] = 3;

        // Is digital
        edid[20] = 0b10000000;

        // Size (mm)
        CGSize size = CGDisplayScreenSize(displayId);
        if (isfinite(size.width) && isfinite(size.height) &&
            size.width > 0 && size.width <= 4095 &&
            size.height > 0 && size.height <= 4095
        ) {
            unsigned widthMM = (unsigned) lround(size.width);
            unsigned heightMM = (unsigned) lround(size.height);
            long widthCM = lround(size.width / 10.0);
            long heightCM = lround(size.height / 10.0);

            if (widthCM > 0 && widthCM <= 255 && heightCM > 0 && heightCM <= 255) {
                edid[21] = (uint8_t) widthCM;
                edid[22] = (uint8_t) heightCM;
            }

            edid[54] = 0x01;
            edid[55] = 0x01;
            edid[66] = (uint8_t) widthMM;
            edid[67] = (uint8_t) heightMM;
            edid[68] = (uint8_t) (((widthMM >> 8) << 4) | (heightMM >> 8));
        }

        // Name
        static const char name[] = "Built-in";

        edid[75] = 0xFC;
        memset(edid + 77, ' ', 13);
        memcpy(edid + 77, name, sizeof(name) - 1);
        edid[77 + sizeof(name) - 1] = '\n';

        // Checksum
        unsigned sum = 0;
        for (size_t i = 0; i < 127; ++i)
            sum += edid[i];
        edid[127] = (uint8_t)(0u - sum);
        
        return [[KTByteArray alloc] initWithElements:(int8_t*)edid
                                              length:128
                                            makeCopy:NO];
    }

    // Iterate over external displays

    uint32_t vendorId = CGDisplayVendorNumber(displayId);
    uint32_t productId = CGDisplayModelNumber(displayId);

    io_iterator_t iterator;
    io_service_t service;

#if !TARGET_CPU_ARM64    // For x86 (intel)

    CFDictionaryRef info;

    if (IOServiceGetMatchingServices(MACH_PORT_NULL, IOServiceMatching("IODisplayConnect"), &iterator) != 0)
        return nil;

    while ((service = IOIteratorNext(iterator)) != 0){
        info = IODisplayCreateInfoDictionary(service, kIODisplayOnlyPreferredName);
        IOObjectRelease(service);
        if (!info) continue;

        CFNumberRef vendorIDRef = (CFNumberRef)CFDictionaryGetValue(info, CFSTR(kDisplayVendorID));
        CFNumberRef productIDRef = (CFNumberRef)CFDictionaryGetValue(info, CFSTR(kDisplayProductID));
        if (!vendorIDRef || !productIDRef) {
            CFRelease(info);
            continue;
        }

        unsigned int currentVendorId, currentProductId;
        CFNumberGetValue(vendorIDRef, kCFNumberIntType, &currentVendorId);
        CFNumberGetValue(productIDRef, kCFNumberIntType, &currentProductId);

        if (vendorId != currentVendorId || productId != currentProductId) {
            CFRelease(info);
            continue;
        }

        CFDataRef edidData = CFDictionaryGetValue(info, CFSTR(kIODisplayEDIDKey));

        CFIndex length = edidData ? CFDataGetLength(edidData) : 0;
        if (length < 128 || length > INT32_MAX) {
            CFRelease(info);
            continue;
        }
        KTByteArray* result = [[KTByteArray alloc] initWithElements:(const int8_t*)CFDataGetBytePtr(edidData)
                                                             length:(int32_t)length
                                                           makeCopy:YES];
        CFRelease(info);
        IOObjectRelease(iterator);
        return result;
    }

#else   // For apple-silicon

    if (IOServiceGetMatchingServices(MACH_PORT_NULL, IOServiceMatching("DCPAVServiceProxy"), &iterator) != 0)
        return nil;

    while ((service = IOIteratorNext(iterator)) != 0) {
        CFStringRef location = (CFStringRef) IORegistryEntrySearchCFProperty(service, kIOServicePlane, CFSTR("Location"), kCFAllocatorDefault, kIORegistryIterateRecursively);
        if (location == NULL || CFStringCompare(CFSTR("External"), location, 0) != 0)
            continue;

        IOAVServiceRef avService = IOAVServiceCreateWithService(kCFAllocatorDefault, service);
        if (avService == NULL)
            continue;

        CFDataRef edidData = NULL;
        IOReturn edidResult = IOAVServiceCopyEDID(avService, &edidData);
        if (edidResult != kIOReturnSuccess || edidData == NULL)
            continue;
        
        CFIndex length = CFDataGetLength(edidData);
        if (length < 128 || length > INT32_MAX) {
            CFRelease(edidData);
            continue;
        }

        const char* data = (const char*)CFDataGetBytePtr(edidData);
        int currentVendorId = (int)data[8] << 8 | data[9];
        int currentProductId = ((int)data[10] & 0xFF) | ((int)data[11] << 8);

        if (currentVendorId != vendorId || currentProductId != productId) {
            CFRelease(edidData);
            continue;
        }

        KTByteArray* result = [[KTByteArray alloc] initWithElements:(int8_t*)data
                                                             length:(int32_t)length
                                                           makeCopy:YES];
        CFRelease(edidData);
        IOObjectRelease(iterator);
        return result;
    }
#endif
    IOObjectRelease(iterator);
    return nil;
}

static DisplayDesc* createDisplayFromNSScreen(NSScreen* screen) {
    NSNumber* number = screen.deviceDescription[@"NSScreenNumber"];
    KTString* displayId = [[KTString alloc] initWithNSString:number.stringValue ?: @""];
    KTString* name = [[KTString alloc] initWithNSString:screen.localizedName ?: @""];

return [[DisplayDesc alloc] initWithId_:displayId
                                   name:name
                                   info:createInfoFromNSScreen(screen)
                                   edid:createEdidFromNSScreen(screen)];
}

// ===========================

static id _Nullable screenObserver;

@implementation NativeKt (display)

+ (void) init { }

+ (DisplayDesc*) getPrimaryDisplay {
    return createDisplayFromNSScreen(NSScreen.screens.firstObject);
}

+ (KTArray*) getDisplays {
    // Wrap each NSScreen to Display
    NSArray* screens = [NSScreen screens];
    KTArray* result = [[KTArray alloc] initWithCapacity:(int32_t)screens.count];
    for(int32_t i = 0; i < screens.count; i++)
        [result addObject:createDisplayFromNSScreen(screens[i])];
    return result;
}

+ (void)subscribe:(OnDisplayChangedCallback* _Nonnull)onChanged {
    [ThreadUtilities performOnMainThread:YES block:^{
        screenObserver = [[NSNotificationCenter defaultCenter]
            addObserverForName:NSApplicationDidChangeScreenParametersNotification
                        object:nil
                         queue:nil
                    usingBlock:^(NSNotification *notification) {
                        [onChanged invoke];
                    }];
    }];
}

+ (void)unsubscribe {
    [ThreadUtilities performOnMainThread:YES block:^{
        [[NSNotificationCenter defaultCenter] removeObserver:screenObserver];
        screenObserver = nil;
    }];
}

@end
