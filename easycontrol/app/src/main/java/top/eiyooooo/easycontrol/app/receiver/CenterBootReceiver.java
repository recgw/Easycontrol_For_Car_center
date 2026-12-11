package top.eiyooooo.easycontrol.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import top.eiyooooo.easycontrol.app.entity.AppData;
import top.eiyooooo.easycontrol.app.helper.CenterAlarm;
import top.eiyooooo.easycontrol.app.helper.L;

// 开机或应用更新后重新安排兜底上报（系统会清空已安排的闹钟）
public class CenterBootReceiver extends BroadcastReceiver {

  private static final String ACTION_QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON";

  @Override
  public void onReceive(Context context, Intent intent) {
    String action = intent.getAction();
    if (action == null) return;
    if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
      && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
      && !ACTION_QUICKBOOT.equals(action)) return;
    final PendingResult pendingResult = goAsync();
    final Context appContext = context.getApplicationContext();
    new Thread(() -> {
      try {
        AppData.initContext(appContext);
        CenterAlarm.sync(appContext);
      } catch (Throwable e) {
        L.log("center", "boot schedule error: " + e);
      } finally {
        pendingResult.finish();
      }
    }).start();
  }
}