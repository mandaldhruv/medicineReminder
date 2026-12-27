package com.family.medicinereminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class RestoreReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        AlarmScheduler.refresh(context, !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()));
    }
}
