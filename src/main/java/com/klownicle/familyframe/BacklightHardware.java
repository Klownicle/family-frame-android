package com.klownicle.familyframe;

/** Capability checks for the supported PWM control; no firmware-build allowlist. */
final class BacklightHardware {
    static boolean supports(int api,String powerPath,String driverPath){
        return api>=27&&"/sys/devices/platform/backlight/backlight/backlight/bl_power".equals(powerPath)&&"/sys/bus/platform/drivers/pwm-backlight".equals(driverPath);
    }
    private BacklightHardware(){}
}
