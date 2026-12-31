# Wolf Vision+ 0.9.0
Wolfrivex Labs • Standalone Android test build • Android 12 and newer
Package com.wolfrivex.visionplus.live. This has its own app data and can coexist with Wolf Fusion.

## Phone camera
Allow camera access. Use the front or rear camera with consent. Drag a rectangle to cover a fixed area. Clear zone removes it. The preview mask can be switched off. Recording enables masking and makes a silent processed draft up to 30 seconds long. Use Import clip for the first 30 seconds of an existing video. Imported originals are untouched and fixed zones do not carry over. Inspect the result at half speed before saving a copy. Discard unsafe drafts. A processed draft can remain in private cache after interruption.

In Settings, keep full-frame cover enabled for clips when no face is detected. If one face is found, others could still be missed. Text, reflections, backgrounds and voices in original files can identify people. Never assume anonymity.

## Glasses
Select Glasses in the top bar. This is a developer preview with Meta DAT 1.2.0 and zero placeholder credentials. It needs developer access, a paired supported device, Meta AI registration with internet, Nearby devices and camera permission. Choose Connect Meta AI and Start preview. Tap Start preview again after granting access if needed. If registration is denied, use the phone camera or import a transferred clip instead.

The glasses feed requests 7 fps. Actual performance is unknown. Unmasked frames are processed in memory on the phone. The preview is monochrome with solid face covers. It blanks when no face is found. It does not record or affect the glasses' own recordings. Check with volunteers only. Test permission denial, a blank wall, profile views, two participants and disconnects. Hardware testing is pending.

## Source
Derived from Wolf Fusion 0.8.0. Standalone camera and glasses preview only. GPL-3.0-only for application code. See META-SDK-TERMS.txt for separate terms of Meta components.
Use Gradle 8.13, JDK 17, Android SDK 36 and build tools 36.0.0. Set ANDROID_HOME and run gradle :app:assembleDebug. For production register the new package, callback wolfvisionpluslive and signing identity with Meta, and configure datId and datToken privately. Signing keys are excluded. Run bash check.sh for JVM logic checks.
