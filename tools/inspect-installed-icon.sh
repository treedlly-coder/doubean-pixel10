#!/usr/bin/env bash
# An independent, temporary emulator-only reader. No network permission or app data access.
set -euo pipefail
output="$PWD/rendered"
mkdir -p "$output"
work="$(mktemp -d)"
cd "$work"
bt="$ANDROID_HOME/build-tools/37.0.0"
api="$ANDROID_HOME/platforms/android-37.0/android.jar"
if [ ! -f "$api" ]; then api="$ANDROID_HOME/platforms/android-37/android.jar"; fi
test -f "$api"
cat > AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.doubean.iconcheck">
    <uses-sdk android:minSdkVersion="36" android:targetSdkVersion="36" />
    <queries><package android:name="com.github.bumblebee202111.doubean.pixel10" /></queries>
    <application android:debuggable="true">
        <activity android:name=".Probe" android:exported="true"/>
    </application>
</manifest>
XML
cat > Probe.java <<'JAVA'
package dev.doubean.iconcheck;
import android.graphics.*;
import android.graphics.drawable.*;
import java.io.*;

public final class Probe extends android.app.Activity {
    private Bitmap render(Drawable image, String name, int size) throws IOException {
        Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        image.setBounds(0,0,size,size);
        image.draw(new Canvas(bitmap));
        try (OutputStream out=openFileOutput(name+".png",MODE_PRIVATE)) {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        return bitmap;
    }
    private void check(Bitmap bmp, int color, int x, int y) {
        int actual=bmp.getPixel(x,y);
        if (actual!=color) throw new AssertionError(x+","+y+" actual "+Integer.toHexString(actual));
    }
    private void contour(Bitmap bmp, int color) {
        check(bmp,color,133,204);
        check(bmp,color,299,204);
        check(bmp,color,216,308);
        check(bmp,color,216,122);
    }
    @Override public void onCreate(android.os.Bundle args) {
        super.onCreate(args);
        try {
            AdaptiveIconDrawable icon=(AdaptiveIconDrawable)getPackageManager()
                .getApplicationIcon("com.github.bumblebee202111.doubean.pixel10");
            Bitmap full=render(icon,"adaptive",432);
            Bitmap small=render(icon,"small",96);
            Bitmap color=render(icon.getForeground(),"cup",432);
            Bitmap mono=render(icon.getMonochrome(),"mono",432);
            contour(color,0xff49250f);
            contour(mono,Color.WHITE);
            if (Color.alpha(mono.getPixel(216,212))!=0 || color.getPixel(216,212)==0xff49250f)
                throw new AssertionError("cup interior");
            // A launcher may choose a different mask. Check coverage in each quadrant.
            for (int[] area : new int[][] {{9,40,34,57},{62,40,87,57},{40,68,57,90},{40,7,57,28}}) {
                int ink=0;
                for (int x=area[0];x<area[2];x++) for (int y=area[1];y<area[3];y++) {
                    int p=small.getPixel(x,y);
                    if (Color.alpha(p)>230 && Color.red(p)<110 && Color.green(p)<80) ink++;
                }
                if (ink < 16) throw new AssertionError("missing outline at "+area[0]+","+area[1]);
            }
            android.util.Log.i("SignedIcon","PASS installed adaptive and monochrome cup, left right base rim at 432 and colored 96px mask");
            finish();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
JAVA
mkdir -p classes dex
javac --release 17 -cp "$api" -d classes Probe.java
"$bt/d8" --min-api 36 --lib "$api" --output dex classes/dev/doubean/iconcheck/Probe.class
"$bt/aapt2" link -I "$api" --manifest AndroidManifest.xml -o unsigned.apk
zip -qj unsigned.apk dex/classes.dex
"$bt/zipalign" -f 4 unsigned.apk aligned.apk
keytool -genkeypair -noprompt -keystore test.p12 -storepass android -keypass android -alias test -dname CN=Emulator -keyalg RSA -validity 1
"$bt/apksigner" sign --ks test.p12 --ks-pass pass:android --out test.apk aligned.apk
adb install test.apk
adb logcat -c
adb shell am start -W -n dev.doubean.iconcheck/.Probe
sleep 2
adb logcat -d -s SignedIcon:I AndroidRuntime:E > result.log
cat result.log
for img in adaptive small cup mono; do
    adb exec-out run-as dev.doubean.iconcheck cat "files/$img.png" > "$output/$img.png"
    test -s "$output/$img.png"
done
grep -F 'PASS installed adaptive and monochrome' result.log
adb uninstall dev.doubean.iconcheck
