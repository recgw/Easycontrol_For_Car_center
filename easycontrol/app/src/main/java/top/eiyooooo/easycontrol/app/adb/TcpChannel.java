package top.eiyooooo.easycontrol.app.adb;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;

public class TcpChannel implements AdbChannel {
  // 建立TCP连接的超时
  private static final int CONNECT_TIMEOUT = 4000;
  // 握手（CNXN/AUTH）阶段的读超时：手机待机或adbd卡住时不能无限阻塞，也不能过早判死
  private static final int HANDSHAKE_TIMEOUT = 4000;

  private final Socket socket = new Socket();
  private final InputStream inputStream;
  private final OutputStream outputStream;

  public TcpChannel(String host, int port, boolean test) throws IOException {
    socket.setTcpNoDelay(true);
    socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT);
    // 握手阶段统一设置读超时，连接成功后由 Adb.connect 清除
    socket.setSoTimeout(HANDSHAKE_TIMEOUT);
    inputStream = socket.getInputStream();
    outputStream = socket.getOutputStream();
  }

  // 调整读超时，0为无限等待
  public void setSoTimeout(int timeout) {
    try {
      socket.setSoTimeout(timeout);
    } catch (IOException ignored) {
    }
  }

  @Override
  public void write(ByteBuffer data) throws IOException {
    outputStream.write(data.array());
  }

  @Override
  public void flush() throws IOException {
    outputStream.flush();
  }

  @Override
  public ByteBuffer read(int size) throws IOException {
    byte[] buffer = new byte[size];
    int bytesRead = 0;
    while (bytesRead < size) {
      int bytesRemaining = size - bytesRead;
      int read = inputStream.read(buffer, bytesRead, bytesRemaining);
      if (read == -1) break;
      bytesRead += read;
    }
    return ByteBuffer.wrap(buffer);
  }

  @Override
  public void close() {
    try {
      outputStream.close();
      inputStream.close();
      socket.close();
    } catch (Exception ignored) {
    }
  }
}
