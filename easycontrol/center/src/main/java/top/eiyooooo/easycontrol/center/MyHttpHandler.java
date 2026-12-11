package top.eiyooooo.easycontrol.center;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public class MyHttpHandler implements HttpHandler {
  private static final Double VERSION = 4.0;
  private static final int POST_DEVICE = 1;
  private static final int GET_DEVICE = 2;

  private static final int RESPONSE_ERROR = 100;
  private static final int RESPONSE_OK = 101;
  // 请求体上限，防止超大请求占用内存
  private static final int MAX_BODY_LENGTH = 64 * 1024;

  @Override
  public void handle(HttpExchange httpExchange) {
    JSONObject response = new JSONObject();
    try {
      JSONObject params = getRequestParam(httpExchange);
      handleParam(params, response);
    } catch (Exception e) {
      // 任何异常都必须返回响应，否则客户端只能等超时
      setError(response, "请求格式错误: " + e.getClass().getSimpleName());
      Center.log("Bad request: " + e);
    }
    try {
      writeResponse(httpExchange, response);
    } catch (IOException ignored) {
    }
  }

  private static void setError(JSONObject response, String msg) {
    try {
      response.put("status", RESPONSE_ERROR);
      response.put("msg", msg);
    } catch (Exception ignored) {
    }
  }

  private static void handleParam(JSONObject params, JSONObject response) throws Exception {
    // 版本不符
    double clientVersion = params.optDouble("version", 0);
    if (clientVersion < VERSION.intValue() || clientVersion > VERSION.intValue() + 1) {
      response.put("status", RESPONSE_ERROR);
      response.put("msg", "版本不符，Center版本为" + VERSION);
      return;
    }
    // 获取用户
    String name = params.optString("easycontrol_one_one", "");
    String password = params.optString("easycontrol_two_two", "");
    if (name.isEmpty() || password.isEmpty()) {
      setError(response, "用户名或密码为空");
      return;
    }
    // 用户名限制长度，避免异常超长键
    if (name.length() > 64) {
      setError(response, "用户名过长");
      return;
    }
    User user = getUser(name, password);
    // 用户不存在
    if (user == null) {
      response.put("status", RESPONSE_ERROR);
      response.put("msg", "密码错误或用户已存在");
      return;
    }
    // 分发处理
    response.put("status", RESPONSE_OK);
    response.put("msg", "成功");
    switch (params.optInt("handle", 0)) {
      case POST_DEVICE: {
        postDevice(user, params, response);
        break;
      }
      case GET_DEVICE: {
        getDevice(user, params, response);
        break;
      }
    }
  }

  // 获取请求参数
  private static JSONObject getRequestParam(HttpExchange httpExchange) throws IOException {
    StringBuilder paramStr = new StringBuilder();
    try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(httpExchange.getRequestBody(), StandardCharsets.UTF_8))) {
      String line;
      while ((line = bufferedReader.readLine()) != null) {
        paramStr.append(line);
        if (paramStr.length() > MAX_BODY_LENGTH) throw new IOException("request body too large");
      }
    }
    return new JSONObject(paramStr.toString());
  }

  private static void postDevice(User user, JSONObject params, JSONObject response) throws Exception {
    String uuid = params.getString("uuid");
    int adbPort = params.getInt("adbPort");
    String ipv4 = params.optString("ipv4", "");
    String ipv6 = params.optString("ipv6", "");
    // 地址与端口都没意义的上报直接忽略，避免脏数据
    if (uuid.isEmpty() || adbPort <= 0 || adbPort > 65535) {
      setError(response, "设备参数错误");
      return;
    }
    User.Device postDevice = user.getDevice(uuid);
    boolean isNew = postDevice == null;
    if (isNew) {
      postDevice = new User.Device(uuid);
      user.devices.add(postDevice);
    }
    postDevice.update(ipv4, ipv6, adbPort, System.currentTimeMillis());
    Center.log((isNew ? "New Device" : "Post Device") + ",Name=" + user.name + ",UUID=" + uuid + ",AdbPort=" + adbPort);
  }

  private static void getDevice(User user, JSONObject params, JSONObject response) throws Exception {
    JSONArray deviceArray = new JSONArray();
    for (User.Device device : user.devices) deviceArray.put(device.toJson());
    response.put("deviceArray", deviceArray);
    Center.log("Get Device,Name=" + user.name + ",Count=" + user.devices.size());
  }

  private static User getUser(String name, String password) {
    User user = Center.users.get(name);
    // 没有则创建一个（并发下只允许一个成功创建）
    if (user == null) {
      User newUser = new User(name, password);
      User oldUser = Center.users.putIfAbsent(name, newUser);
      if (oldUser == null) {
        Center.log("New User,Name=" + name);
        return newUser;
      }
      user = oldUser;
    }
    return Objects.equals(user.password, password) ? user : null;
  }

  private static void writeResponse(HttpExchange httpExchange, JSONObject response) throws IOException {
    httpExchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");

    byte[] responseContentByte = response.toString().getBytes(StandardCharsets.UTF_8);
    httpExchange.sendResponseHeaders(200, responseContentByte.length);

    OutputStream out = httpExchange.getResponseBody();
    out.write(responseContentByte);
    out.flush();
    out.close();
  }
}