# 易控车机版(Easycontrol_For_Car)编译说明

### 此方法编译的apk不包含签名部分设备可能无法使用

### 注意：需要GitHub账号

<img src="pic/build/1-2.webp">

<img src="pic/build/3-7.webp">

<img src="pic/build/8-9.webp">

## 项目有更新时切换到对应分支后按下图所示操作后重新执行上面的操作
<img src="pic/build/update.webp">

## 中心服务器（可选模块）

`center` 模块是独立的命令行程序，不参与apk构建。需要部署中心服务器时执行：

```
gradlew :center:shadowJar
```

产物为 `easycontrol/center/build/libs/center-all.jar`，用 `java -jar center-all.jar` 启动，默认监听8866端口。