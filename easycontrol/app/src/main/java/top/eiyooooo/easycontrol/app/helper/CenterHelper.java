package top.eiyooooo.easycontrol.app.helper;

import android.util.Pair;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import top.eiyooooo.easycontrol.app.R;
import top.eiyooooo.easycontrol.app.adb.Adb;
import top.eiyooooo.easycontrol.app.entity.AppData;
import top.eiyooooo.easycontrol.app.entity.Device;

// 中心服务器：负责上报本机ADB地址、拉取同账号下的设备列表，并自动落库
public class CenterHelper {
  // 检查结果回调，在主线程执行，error 为 null 表示成功
  public interface OnCheckFinish {
    void run(String error);
  }

  private static final double VERSION = 4.0;
  private static final int POST_DEVICE = 1;
  private static final int GET_DEVICE = 2;
  // 轮询间隔
  private static final long POLL_INTERVAL = 1000 * 60 * 2;
  // 单个设备探活超时
  private static final int CONNECT_TIMEOUT = 3000;

  // 本次探活通过的中心设备，仅存在内存中，用于隐藏已下线设备
  private static final Set<String> onlineCenterUuids = Collections.synchronizedSet(new HashSet<>());

  private static DeviceListAdapter deviceListAdapter;
  private static boolean isPolling = false;

  private static final Runnable pollRunnable = new Runnable() {
    @Override
    public void run() {
      if (!isPolling) return;
      checkCenter(null);
      AppData.uiHandler.postDelayed(this, POLL_INTERVAL);
    }
  };

  // 列表适配器由主界面设置，中心设备变更后用于刷新列表
  public static void setDeviceListAdapter(DeviceListAdapter adapter) {
    deviceListAdapter = adapter;
  }

  // 开始轮询（主界面存活期间）
  public static void startPolling() {
    if (isPolling) return;
    isPolling = true;
    AppData.uiHandler.post(pollRunnable);
  }

  // 停止轮询
  public static void stopPolling() {
    isPolling = false;
    AppData.uiHandler.removeCallbacks(pollRunnable);
  }

  public static boolean isCenterDeviceOnline(String uuid) {
    return onlineCenterUuids.contains(uuid);
  }

  // 立即检查一次
  public static void checkCenter(OnCheckFinish handleFunction) {
    new Thread(() -> {
      String error = null;
      boolean needRefresh = false;
      try {
        String centerAddress = AppData.setting.getCenterAddress().trim();
        if (centerAddress.isEmpty()) {
          // 未配置中心服务器：清空在线状态并清除之前由中心下发的设备
          if (!onlineCenterUuids.isEmpty()) {
            onlineCenterUuids.clear();
            needRefresh = true;
          }
          if (deleteCenterDevices()) needRefresh = true;
        } else {
          Pair<ArrayList<String>, ArrayList<String>> ipAddressList = PublicTools.getIp();
          // 上报本机地址（仅被控端需要）
          if (AppData.setting.getCenterAdbPort() != -1) {
            postDevice(centerAddress, ipAddressList);
            lastPostTime = System.currentTimeMillis();
          }
          // 拉取设备列表
          needRefresh = getDevice(centerAddress, ipAddressList.second.size() > 0);
        }
      } catch (Exception e) {
        error = e.getMessage() == null ? String.valueOf(e) : e.getMessage();
        L.log("center", error);
      } finally {
        boolean refresh = needRefresh;
        final String finalError = error;
        AppData.uiHandler.post(() -> {
          if (refresh && deviceListAdapter != null) deviceListAdapter.update();
          if (handleFunction != null) handleFunction.run(finalError);
        });
      }
    }).start();
  }

  // 上报本机地址
  private static void postDevice(String centerAddress, Pair<ArrayList<String>, ArrayList<String>> ipAddressList) throws Exception {
    JSONObject postDevice = createCenterPacket(POST_DEVICE);
    postDevice.put("uuid", AppData.setting.getLocalUUID());
    postDevice.put("ipv4", ipAddressList.first.size() > 0 ? ipAddressList.first.get(0) : "");
    postDevice.put("ipv6", ipAddressList.second.size() > 0 ? ipAddressList.second.get(0) : "");
    postDevice.put("adbPort", AppData.setting.getCenterAdbPort());
    NetHelper.getJson(centerAddress, postDevice);
  }

  // 上次上报成功的时间，用于后台兜底上报去重
  private static volatile long lastPostTime = 0;
  // 后台兜底上报的最小间隔，前台上报过就跳过
  private static final long POST_INTERVAL = 1000 * 60 * 10;

  // 本机是否需要向中心上报（已配置中心地址且开启了被控端ADB端口）
  public static boolean canReport() {
    if (AppData.setting == null) return false;
    return !AppData.setting.getCenterAddress().trim().isEmpty() && AppData.setting.getCenterAdbPort() != -1;
  }

  // 后台兜底上报一次（在后台线程调用）。返回是否已向中心上报
  public static boolean postDeviceOnce() {
    try {
      if (!canReport()) return false;
      // 前台轮询刚上报过，跳过本次，避免重复请求
      if (System.currentTimeMillis() - lastPostTime < POST_INTERVAL) return true;
      postDevice(AppData.setting.getCenterAddress().trim(), PublicTools.getIp());
      lastPostTime = System.currentTimeMillis();
      return true;
    } catch (Exception e) {
      L.log("center", "post device error: " + e);
      return false;
    }
  }

  // 拉取设备列表，返回设备列表是否发生变化（用于决定是否刷新界面）
  private static boolean getDevice(String centerAddress, boolean canConnectIpv6) throws Exception {
    JSONObject getDevice = NetHelper.getJson(centerAddress, createCenterPacket(GET_DEVICE));
    JSONArray deviceArray = getDevice.getJSONArray("deviceArray");
    String localUUID = AppData.setting.getLocalUUID();
    Set<String> newOnline = new HashSet<>();
    boolean changed = false;
    for (int i = 0; i < deviceArray.length(); i++) {
      JSONObject jsonObject = deviceArray.getJSONObject(i);
      String uuid = jsonObject.optString("uuid", "");
      // 跳过本机与无效设备
      if (uuid.isEmpty() || uuid.equals(localUUID)) continue;
      int adbPort = jsonObject.optInt("adbPort", -1);
      if (adbPort <= 0 || adbPort > 65535) continue;
      // 选择最佳地址，IPv6优先，不通时回退到IPv4
      String ipv4 = jsonObject.optString("ipv4", "");
      String ipv6 = jsonObject.optString("ipv6", "");
      String primary = (canConnectIpv6 && !ipv6.isEmpty()) ? ipv6 : ipv4;
      String secondary = primary.equals(ipv6) ? ipv4 : ipv6;
      String address = null;
      // 首个候选地址作为兜底：即使探活不通也要保留设备，避免待机后从列表消失
      String fallbackAddress = null;
      for (String candidate : new String[]{primary, secondary}) {
        if (candidate == null || candidate.isEmpty()) continue;
        // IPv6 需要方括号，探活时去掉
        String host = candidate;
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        else if (host.contains(":") && !host.startsWith("[")) candidate = "[" + host + "]";
        if (fallbackAddress == null) fallbackAddress = candidate + ":" + adbPort;
        if (isReachable(host, adbPort)) {
          address = candidate + ":" + adbPort;
          break;
        }
      }
      boolean online = address != null;
      if (!online) address = fallbackAddress;
      if (address == null) continue;
      int connection = online ? 1 : 2;
      // 写入数据库
      Device device = AppData.dbHelper.getByUUID(uuid);
      if (device == null) {
        device = Device.getDefaultDevice(uuid, Device.TYPE_CENTER);
        device.address = address;
        device.connection = connection;
        AppData.dbHelper.insert(device);
        changed = true;
      } else if (device.isCenterDevice()) {
        boolean dirty = false;
        if (!address.equals(device.address)) {
          device.address = address;
          dirty = true;
        }
        if (device.connection != connection) {
          device.connection = connection;
          dirty = true;
        }
        if (dirty) {
          AppData.dbHelper.update(device);
          changed = true;
        }
      } else {
        // uuid 与本地手动添加的设备冲突，跳过，不覆盖用户配置
        continue;
      }
      if (online) newOnline.add(uuid);
    }
    // 在线设备集合变化同样需要刷新
    if (!newOnline.equals(new HashSet<>(onlineCenterUuids))) changed = true;
    onlineCenterUuids.clear();
    onlineCenterUuids.addAll(newOnline);
    return changed;
  }

  // 清除数据库里由中心下发的设备，返回是否删除过
  private static boolean deleteCenterDevices() {
    boolean deleted = false;
    for (Device device : AppData.dbHelper.getAll()) {
      if (!device.isCenterDevice()) continue;
      AppData.dbHelper.delete(device);
      // 同时释放该设备的ADB连接
      Adb adb = Adb.adbMap.remove(device.uuid);
      if (adb != null) adb.close();
      deleted = true;
    }
    return deleted;
  }

  private static boolean isReachable(String host, int port) {
    try (Socket testSocket = new Socket()) {
      testSocket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT);
      return true;
    } catch (Exception ignored) {
      return false;
    }
  }

  private static JSONObject createCenterPacket(int handle) throws Exception {
    JSONObject jsonObject = new JSONObject();
    jsonObject.put("version", VERSION);
    jsonObject.put("easycontrol_one_one", AppData.setting.getCenterName());
    jsonObject.put("easycontrol_two_two", AppData.setting.getCenterPassword());
    jsonObject.put("handle", handle);
    return jsonObject;
  }
}