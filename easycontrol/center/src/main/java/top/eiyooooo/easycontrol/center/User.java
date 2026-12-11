package top.eiyooooo.easycontrol.center;

import org.json.JSONObject;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

public class User {
  public final String name;
  public String password;
  public final CopyOnWriteArrayList<Device> devices = new CopyOnWriteArrayList<>();

  public User(String name, String password) {
    this.name = name;
    this.password = password;
  }

  public Device getDevice(String uuid) {
    for (Device device : devices) if (Objects.equals(device.uuid, uuid)) return device;
    return null;
  }

  static class Device {
    private final String uuid;
    private final Object lock = new Object();
    private int adbPort;
    private String ipv6 = "";
    private String ipv4 = "";
    private long lastPostTime;

    public Device(String uuid) {
      this.uuid = uuid;
    }

    public void update(String ipv4, String ipv6, int adbPort, long lastPostTime) {
      synchronized (lock) {
        this.ipv4 = ipv4;
        this.ipv6 = ipv6;
        this.adbPort = adbPort;
        this.lastPostTime = lastPostTime;
      }
    }

    public JSONObject toJson() {
      JSONObject tmp = new JSONObject();
      synchronized (lock) {
        tmp.put("uuid", uuid);
        tmp.put("ipv4", ipv4);
        tmp.put("ipv6", ipv6);
        tmp.put("adbPort", adbPort);
      }
      return tmp;
    }

    public long getLastPostTime() {
      synchronized (lock) {
        return lastPostTime;
      }
    }
  }
}