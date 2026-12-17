package com.example.galaxyhome;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;

/** 설정처럼 홈 화면 위에 뜨는 화면. 모두 같은 움직임으로 열리고 닫힌다. */
abstract class SubActivity extends Activity {
    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Lang.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.screen_in, R.anim.screen_hold);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.screen_hold, R.anim.screen_out);
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void finish() {
        super.finish();
        if (Build.VERSION.SDK_INT < 34) overridePendingTransition(R.anim.screen_hold, R.anim.screen_out);
    }
}
