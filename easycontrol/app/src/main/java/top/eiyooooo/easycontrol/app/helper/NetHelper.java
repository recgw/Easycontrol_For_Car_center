package top.eiyooooo.easycontrol.app.helper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import top.eiyooooo.easycontrol.app.R;
import top.eiyooooo.easycontrol.app.entity.AppData;

// 中心服务器通信，协议为 HTTP POST + JSON
public class NetHelper {
  public static final int RESPONSE_ERROR = 100;
  public static final int RESPONSE_OK = 101;

  public static JSONObject getJson(String url, JSONObject post) throws IOException, JSONException {
    HttpURLConnection connection = (HttpURLConnection) (new URL(url)).openConnection();
    try {
      connection.setConnectTimeout(5000);
      connection.setReadTimeout(5000);
      connection.setDoOutput(true);
      connection.setDoInput(true);
      connection.setUseCaches(false);
      connection.setRequestMethod(post == null ? "GET" : "POST");
      if (post != null) {
        connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        byte[] body = post.toString().getBytes(StandardCharsets.UTF_8);
        connection.setRequestProperty("Content-Length", String.valueOf(body.length));
        try (OutputStream outputStream = connection.getOutputStream()) {
          outputStream.write(body);
          outputStream.flush();
        }
      }
      int responseCode = connection.getResponseCode();
      if (responseCode != HttpURLConnection.HTTP_OK) throw new IOException(AppData.main.getString(R.string.center_network_error, responseCode));
      StringBuilder responseBody = new StringBuilder();
      try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
        String line;
        while ((line = bufferedReader.readLine()) != null) responseBody.append(line);
      }
      JSONObject jsonObject = new JSONObject(responseBody.toString());
      if (jsonObject.optInt("status", RESPONSE_ERROR) == RESPONSE_ERROR) throw new IOException(jsonObject.optString("msg", AppData.main.getString(R.string.center_network_error, responseCode)));
      return jsonObject;
    } finally {
      connection.disconnect();
    }
  }
}