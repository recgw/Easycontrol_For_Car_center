package top.eiyooooo.easycontrol.app.helper;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import top.eiyooooo.easycontrol.app.receiver.CenterReportReceiver;

// 中心上报的兜底闹钟：被控端退到后台或进程被冻结时，每15分钟唤醒上报一次
public class CenterAlarm {
  // 兜底上报间隔
  public static final long INTERVAL = 1000 * 60 * 15;
  private static final int REQUEST_CODE = 20261210;
  private static final String ACTION = "top.eiyooooo.easycontrol.app.CENTER_REPORT";

  private static PendingIntent getPendingIntent(Context context) {
    Intent intent = new Intent(context, CenterReportReceiver.class);
    intent.setAction(ACTION);
    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
    return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
  }

  // 安排下一次兜底上报，每次触发后在接收器里自续期
  public static void schedule(Context context) {
    AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    if (alarmManager == null) return;
    long triggerAt = System.currentTimeMillis() + INTERVAL;
    PendingIntent pendingIntent = getPendingIntent(context);
    try {
      // 使用允许在Doze下触发的类型，保证熄屏休眠时也能被唤醒；不要求精确闹钟权限
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
      else
        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
    } catch (Exception e) {
      L.log("center", "schedule alarm error: " + e);
    }
  }

  // 取消兜底上报
  public static void cancel(Context context) {
    AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    if (alarmManager == null) return;
    try {
      alarmManager.cancel(getPendingIntent(context));
    } catch (Exception e) {
      L.log("center", "cancel alarm error: " + e);
    }
  }

  // 按当前配置同步：需要上报就安排，否则取消
  public static void sync(Context context) {
    if (CenterHelper.canReport()) schedule(context);
    else cancel(context);
  }
}