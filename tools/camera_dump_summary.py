#!/usr/bin/env python3
"""Summarise `adb shell dumpsys media.camera` output: one block per camera."""
import re, sys

KEYS = [
    "android.lens.facing",
    "android.info.supportedHardwareLevel",
    "android.request.availableCapabilities",
    "android.logicalMultiCamera.physicalIds",
    "android.lens.info.availableFocalLengths",
    "android.lens.info.availableApertures",
    "android.lens.info.availableOpticalStabilization",
    "android.lens.info.minimumFocusDistance",
    "android.lens.info.hyperfocalDistance",
    "android.lens.info.focusDistanceCalibration",
    "android.sensor.info.physicalSize",
    "android.sensor.info.pixelArraySize",
    "android.sensor.info.activeArraySize",
    "android.sensor.info.pixelArraySizeMaximumResolution",
    "android.sensor.info.activeArraySizeMaximumResolution",
    "android.sensor.info.exposureTimeRange",
    "android.sensor.info.maxFrameDuration",
    "android.sensor.info.sensitivityRange",
    "android.sensor.maxAnalogSensitivity",
    "android.sensor.info.colorFilterArrangement",
    "android.sensor.info.whiteLevel",
    "android.sensor.blackLevelPattern",
    "android.sensor.info.timestampSource",
    "android.sensor.orientation",
    "android.control.aeAvailableTargetFpsRanges",
    "android.noiseReduction.availableNoiseReductionModes",
    "android.hotPixel.availableHotPixelModes",
    "android.lens.distortion",
    "android.lens.intrinsicCalibration",
    "android.lens.poseReference",
]

def main(path):
    lines = open(path, errors="replace").read().splitlines()
    cam = None
    out = {}
    i = 0
    head = re.compile(r"== Camera HAL device \S+/(\d+) .* static information")
    tag = re.compile(r"^\s+([A-Za-z0-9_.]+) \([0-9a-f]+\): (\w+)\[(\d+)\]")
    while i < len(lines):
        m = head.search(lines[i])
        if m:
            cam = m.group(1); out[cam] = {}
        elif cam is not None:
            t = tag.match(lines[i])
            if t and t.group(1) in KEYS:
                vals = []
                j = i + 1
                while j < len(lines) and lines[j].strip().startswith("["):
                    vals.append(lines[j].strip().strip("[]").strip()); j += 1
                out[cam].setdefault(t.group(1), " ".join(vals))
        i += 1
    for cam, d in out.items():
        print(f"## camera {cam}")
        for k in KEYS:
            if k in d:
                print(f"{k.replace('android.', '')}: {d[k]}")
        print()

if __name__ == "__main__":
    main(sys.argv[1])
