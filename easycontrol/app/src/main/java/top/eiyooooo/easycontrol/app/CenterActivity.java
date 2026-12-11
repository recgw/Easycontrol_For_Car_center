package top.eiyooooo.easycontrol.app;

import android.app.Activity;
import android.app.Dialog;
import android.os.Bundle;
import android.widget.Toast;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import top.eiyooooo.easycontrol.app.databinding.ActivityCenterBinding;
import top.eiyooooo.easycontrol.app.databinding.ItemLoadingBinding;
import top.eiyooooo.easycontrol.app.entity.AppData;
import top.eiyooooo.easycontrol.app.helper.CenterAlarm;
import top.eiyooooo.easycontrol.app.helper.CenterHelper;
import top.eiyooooo.easycontrol.app.helper.PublicTools;

// 中心服务器配置页面
public class CenterActivity extends Activity {

  private ActivityCenterBinding centerActivity;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    PublicTools.setStatusAndNavBar(this);
    PublicTools.setLocale(this);
    centerActivity = ActivityCenterBinding.inflate(this.getLayoutInflater());
    setContentView(centerActivity.getRoot());
    drawUi();
    setButtonListener();
  }

  // 设置当前值
  private void drawUi() {
    String centerAddress = AppData.setting.getCenterAddress();
    if (!centerAddress.isEmpty()) {
      centerActivity.centerAddress.setText(centerAddress);
      centerActivity.centerName.setText(AppData.setting.getCenterName());
      int adbPort = AppData.setting.getCenterAdbPort();
      if (adbPort != -1) centerActivity.centerAdbPort.setText(String.valueOf(adbPort));
    }
  }

  private void setButtonListener() {
    centerActivity.backButton.setOnClickListener(v -> finish());
    centerActivity.ok.setOnClickListener(v -> {
      String centerAddress = String.valueOf(centerActivity.centerAddress.getText()).trim();
      String centerName = String.valueOf(centerActivity.centerName.getText()).trim();
      String centerPassword = String.valueOf(centerActivity.centerPassword.getText()).trim();
      String centerAdbPort = String.valueOf(centerActivity.centerAdbPort.getText()).trim();
      // 全部留空视为关闭中心服务器
      boolean isDisable = centerAddress.isEmpty() && centerName.isEmpty() && centerPassword.isEmpty() && centerAdbPort.isEmpty();
      if (!isDisable && (centerAddress.isEmpty() || centerName.isEmpty())) {
        Toast.makeText(this, getString(R.string.center_config_error), Toast.LENGTH_SHORT).show();
        return;
      }
      // 密码留空表示不修改，但首次配置时必须填写
      if (!isDisable && centerPassword.isEmpty() && AppData.setting.getCenterPassword().isEmpty()) {
        Toast.makeText(this, getString(R.string.center_config_error), Toast.LENGTH_SHORT).show();
        return;
      }
      int adbPort = -1;
      if (!centerAdbPort.isEmpty()) {
        try {
          adbPort = Integer.parseInt(centerAdbPort);
          if (adbPort <= 0 || adbPort > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ignored) {
          Toast.makeText(this, getString(R.string.center_config_error), Toast.LENGTH_SHORT).show();
          return;
        }
      }
      AppData.setting.setCenterAddress(centerAddress);
      AppData.setting.setCenterName(centerName);
      if (!centerPassword.isEmpty()) AppData.setting.setCenterPassword(md5Encode(centerPassword));
      AppData.setting.setCenterAdbPort(adbPort);
      // 按新的配置同步兜底上报（关闭中心时取消）
      CenterAlarm.sync(this);
      // 立即检查一次
      ItemLoadingBinding loadingView = ItemLoadingBinding.inflate(getLayoutInflater());
      Dialog loading = PublicTools.createDialog(this, false, loadingView.getRoot());
      loading.show();
      CenterHelper.checkCenter(error -> {
        loading.cancel();
        Toast.makeText(this, error == null ? getString(R.string.center_check_success) : error, Toast.LENGTH_SHORT).show();
        if (error == null) finish();
      });
    });
  }

  // 与服务端保持一致：客户端提交 MD5 + 固定盐，兼容旧版Center
  private static final String SALT = "Easycontrol";

  private String md5Encode(String str) {
    try {
      return new BigInteger(1, MessageDigest.getInstance("md5").digest((str + SALT).getBytes(StandardCharsets.UTF_8))).toString(16);
    } catch (Exception ignored) {
      return str;
    }
  }
}