# 心脏模型来源与署名

## heart-with-vessels.glb（主用模型）
由两个开放数据集合成：

1. **心脏本体**（4 心腔、4 瓣膜、室间隔、乳头肌，节点名以 `VH_M_` 开头）
   - 3D Reference Organ for Heart, Male, v1.3 — Human Reference Atlas (HuBMAP)
   - https://lod.humanatlas.io/ref-organ/heart-male/v1.3
   - 许可：CC BY 4.0 https://creativecommons.org/licenses/by/4.0/
   - 基于美国国家医学图书馆“可视人体计划”（Visible Human Project）数据。
2. **大血管、冠状动脉、心静脉**（节点名以 `BP3D_` 开头）
   - BodyParts3D, © The Database Center for Life Science licensed under CC Attribution 4.0 International
   - https://dbarchive.biosciencedbc.jp/en/bodyparts3d/
   - 使用的文件：partof_BP3D_4.0_obj_99.zip（2026-11-27 版）

**我们做的修改**：把 BodyParts3D 的血管经缩放、旋转、平移配准到 HRA 心脏上（变换矩阵见 `bp3d_to_hra_transform.npy`，从毫米换算到米），在距心脏中心约 6–7 厘米处裁剪血管，去掉碎片，并按动脉/静脉重新着色。

在应用的“关于”页和开源仓库 README 中保留以上署名。

## hra/heart-male.glb、hra/heart-female.glb
HRA 原始文件，未修改，许可与署名同上第 1 条。
