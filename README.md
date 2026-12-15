# 拆开学 · 一滴血的旅程
使用 PICO Spatial SDK 的心脏结构学习工具。局部拉开、追踪血滴、换角度无标签辨认瓣膜。这是教学示意，不是医学诊断、流体仿真或真实瓣叶开合。

构建需要 JDK 21、Android SDK 35 和已配置的依赖。不要提交 local.properties。复验入口：
```sh
./gradlew --offline --max-workers=2 :app:testDebugUnitTest :app:assembleDebug
```

本源码应用已归档的候选补丁复原。模拟器验过的同版 APK SHA-256 为
`9cf625234f67bf31b104dc849c85a1f431c520c78bbbb4c2cbc4b6d9f99dd907`。
重建的封装字节可能因签名或环境不同。演示不是实体头显实测。

素材：心脏 Human Reference Atlas (HuBMAP), 3D Reference Organ for Heart, Male, v1.3；血管 BodyParts3D, © The Database Center for Life Science。两者均为 CC BY 4.0，血管经配准、裁剪和重新着色。详见 [署名和许可](assets/heart/ATTRIBUTION.md)。
