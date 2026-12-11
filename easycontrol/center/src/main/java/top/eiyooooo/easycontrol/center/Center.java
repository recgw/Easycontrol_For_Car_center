package top.eiyooooo.easycontrol.center;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class Center {
  // 默认端口，可用启动参数覆盖：java -jar center-all.jar 8866
  private static final int DEFAULT_PORT = 8866;

  // 线程池
  private static final ExecutorService executor = new ThreadPoolExecutor(5, 20, 60, TimeUnit.SECONDS, new SynchronousQueue<>(), new ThreadPoolExecutor.CallerRunsPolicy());

  // 用户列表，内存存储，重启即清空（多线程访问，必须使用并发容器）
  public static final ConcurrentHashMap<String, User> users = new ConcurrentHashMap<>();

  public static void main(String[] args) throws IOException {
    int port = DEFAULT_PORT;
    if (args.length > 0) {
      try {
        port = Integer.parseInt(args[0].trim());
      } catch (NumberFormatException ignored) {
        log("端口参数无效，使用默认端口 " + DEFAULT_PORT);
      }
    }
    // 启动检查线程
    executor.execute(Center::checkAddress);
    // 启动Web服务器
    HttpServer httpServer = HttpServer.create(new InetSocketAddress(port), 0);
    httpServer.createContext("/api/", new MyHttpHandler());
    httpServer.setExecutor(executor);
    httpServer.start();
    log("Easycontrol Center started, listen on 0.0.0.0:" + port + ", api path /api/");
  }

  // 清理长时间未上报的设备（30天）
  // 被控端待机、锁屏或应用被系统回收时会长时间无法上报，阈值过短会导致设备从控制端列表中消失，
  // 因此这里只做长期兜底清理，地址是否可达由控制端探活决定
  private static void checkAddress() {
    while (true) {
      try {
        Thread.sleep(60 * 15 * 1000L);
      } catch (InterruptedException e) {
        return;
      }
      long now = System.currentTimeMillis();
      for (User user : users.values()) user.devices.removeIf(device -> now - device.getLastPostTime() > 1000L * 60 * 60 * 24 * 30);
    }
  }

  static void log(String message) {
    String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date());
    System.out.print("[" + time + "] " + message + "\n");
  }
}