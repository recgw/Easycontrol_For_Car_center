package top.eiyooooo.easycontrol.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import top.eiyooooo.easycontrol.app.entity.AppData;
import top.eiyooooo.easycontrol.app.helper.CenterAlarm;
import top.eiyooooo.easycontrol.app.helper.CenterHelper;
import top.eiyooooo.easycontrol.app.helper.L;

// 中心上报的兜底闹钟接收器：进程不在前台甚至被杀时，由系统在闹钟到点时拉起
public class CenterReportReceiver extends BroadcastReceiver {

  @Override
  public void onReceive(Context context, Intent intent) {
    // 网络请求不能在主线程，用 goAsync 保活到处理完成
    final PendingResult pendingResult = goAsync();
    final Context appContext = context.getApplicationContext();
    new Thread(() -> {
      try {
        // 进程可能是被闹钟冷启动的，这里补齐只依赖Context的初始化
        AppData.initContext(appContext);
        if (CenterHelper.canReport()) {
          CenterHelper.postDeviceOnce();
          CenterAlarm.schedule(appContext);
        } else {
          // 中心已关闭或未开启被控端口，停止兜底上报
          CenterAlarm.cancel(appContext);
        }
      } catch (Throwable e) {
        L.log("center", "center report error: " + e);
        // 出错也继续安排下一次，避免一次异常把兜底上报彻底断掉
        CenterAlarm.schedule(appContext);
      } finally {
        pendingResult.finish();
      }
    }).start();
  }
}