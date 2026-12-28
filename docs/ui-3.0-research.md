# E33Chat 3.0 自研 UI：源码调研与落地设计

已定：EC 保留独立产品体验，自写界面，不增加玩家必装前置，不使用 Skija。借鉴机制，不复制上游实现。UI 是 EC 内部独立模块，基础能力不依赖聊天业务，成熟后再评估反哺 AC 和 AtomLib。采用 GLSL 主绘制，排除 NanoVG。以下为设计，非已实现功能。EC b25fe477 含工作区改动，AC 66e3b200。

## 借鉴清单

下列源码链接指向上游 HEAD，短提交记录本次观察点。只审读相关路径，不据此认定全库稳定或兼容八端。

|源码|观察|EC 用法|
|---|---|---|
|[CreativeCore](https://github.com/CreativeMD/CreativeCore/blob/HEAD/src/main/java/team/creative/creativecore/common/gui/GuiParent.java#L616) dcb4df848|flowX 后 flowY 接收宽度|先定正文宽，再用真实字体换行求高。|
|[Lumina](https://github.com/ssbaxys/lumina-ui/blob/HEAD/core/src/main/java/io/github/ssbaxys/lumina/layout/FlexLayout.java#L115) ff3f9812c|主轴 grow/shrink|先做行列、间距、伸缩、上下限和对齐。表情网格按宽度求列数，不实现 CSS。|
|[UniGUI](https://github.com/DeusSixik/UniGUI/blob/HEAD/core/src/main/java/dev/sixik/unigui/api/render/RenderContext.java) 964ddc1b3|圆角、透明度、变换、裁剪上下文|绘制接口只管形状和图像；不放业务、事件或控件。|
|[TesseraUI](https://github.com/Blushister/TesseraUI/blob/HEAD/src/main/java/com/tesseraui/TesseraVirtualList.java#L37) bed49eed1 与 [UniGUI](https://github.com/DeusSixik/UniGUI/blob/HEAD/core/src/main/java/dev/sixik/unigui/widgets/data/VirtualListView.java)|可见区延迟创建，所查路径按固定行高计算|联系人可用等高行；聊天要单独处理变高。|
|[LDLib2](https://github.com/Low-Drag-MC/LDLib2/blob/HEAD/src/main/java/com/lowdragmc/lowdraglib2/gui/ui/UIElement.java#L155) 909b571e3|捕获与冒泡分离|最上层弹窗先处理，再交命中项，未消费的滚轮才交父容器。|
|[owo](https://github.com/wisp-forest/owo-lib/blob/HEAD/src/main/java/io/wispforest/owo/ui/util/FocusHandler.java#L35) 1fb797132|键盘遍历过滤不可聚焦项|Tab 限于活动层。关闭菜单恢复仍存在的原输入框和选区。|
|[ModernUI](https://github.com/BloCamLimb/ModernUI/blob/HEAD/core/src/main/java/icyllis/modernui/view/ViewGroup.java) 89436d517|拦截事件与取消触摸目标|按下后切到拖选、滚动或模态，取消原点击，松开不误发。|
|[ModularUI](https://github.com/CleanroomMC/ModularUI/blob/HEAD/src/main/java/com/cleanroommc/modularui/animation/SequentialAnimator.java) f2aa7210f|可逆序列记住阶段|仅有先后依赖的动效用序列；普通开合从当前进度反向。|
|[MFUI](https://github.com/moheng233/MFUI/blob/HEAD/src/main/java/site/moheng/mfui/util/ScissorStack.java#L17) cb68db38f|入栈处理坐标变换|转入统一空间后与父裁剪求交；空交集不画也不能点。|
|[Componency](https://github.com/Deftu/Componency/blob/HEAD/minecraft/src/main/kotlin/dev/deftu/componency/minecraft/impl/NanoVgImpl.kt#L63)|显式帧及裁剪边界|只借鉴生命周期：由平台桥管理帧，不给每条气泡单独开帧。|

## 第一条路径：输入栏 → 引用胶囊 → 消息列表

以三端 ChatBubbleScreen 为入口（Forge、NeoForge 在 render，Fabric 在根包）。对照 renderSidebar、tickSidebarAnimation、mouseScrolled、mouseClicked、renderMessages、jumpToMessage。保留原生输入、建议、IME、富文本点击和命令发送。UI 提交动作，不能决定私聊接收人。

- 输入栏：附件、表情、发送按内容测量，输入框占余量。扣内边距和可见项间距，触及上下限的项冻结，重分余量。累计边界取整，避免末端漂移。极窄屏折叠或换行需另定交互，不静默藏功能。
- 归属：全局提供颜色语义、间距、字体、圆角和时间。按钮族群管内边距、图标槽及按下、禁用态；发送按钮只派生强调色和动作。引用胶囊管截断与布局，业务给出允许展示的内容。气泡排头像、正文和媒体，消息层决定连续分组。
- 一帧一份几何供绘制、命中、焦点和提示定位。参考 AC 的 InterruptiblePageMotion.Frame 和 retarget，命中用同一时刻的逆变换，并检查裁剪与层级。零缩放不命中；禁用动画直达终态。切屏释放捕获，模态关闭时不点穿。

## 可变高度与成本

Forge 工作区已有跨屏 msgHeightCache、失效与回收，和 integration 54cfcfcc 重叠。先比较三端，避免重复合并。建议按会话维护累计高度数组，二分找首个可见项。批量变更从首处受影响位置重算；只有实际性能数据证明更新代价高时才换索引。

读历史时记住首条可见消息的稳定身份及顶部偏移。上方图片增高 80 像素，滚动距离同步增 80，正在读的文字不动；贴底时维持贴底。跳转引用用同一索引。锚点被删时选相邻存活项，同文消息不能靠文本定位。宽度、字体、字号、影响尺寸的主题和媒体尺寸改变才重测相关项。悬停、纯颜色变化和同尺寸动画帧不重排。切服清旧会话，重载资源丢弃旧字体测量和纹理。

## 绘制验证

EC 自管 Canvas、绘制批次、变换、裁剪、透明度和特效。面板、气泡、描边、渐变等以 GLSL 为主，优先验证 SDF 圆角。共享算法，平台桥负责管线、资源重载、帧缓冲和状态恢复。原版桥接富文本、物品和头像纹理来源。按背景、内容、浮层、模态提交，不跨裁剪边界重排，检查延迟文字是否盖住菜单。用重叠区域区分整组淡出与逐图元乘透明度。真实背景模糊单独验证采样和成本。八端后端适配尚待验证。

## Tabler Outline SVG

Tabler Icons 3.34.1 (MIT): tools/tabler -> tools/generate_svg_icons.py -> GLSL 150. PNGs remain available for fallback and resource packs.

## 已定 D：EC 独立设计语言（待实现）

继承 EC 经典视觉与Tabler SVG，借鉴 AC 的控件组织和状态过渡机制。主题提供语义值，控件族群定义状态和派生规则，页面通过组件契约组合，不逐页重写样式与动效。

| 层级 | 归属与契约 |
|---|---|
| Design Tokens | 定义语义色、字号、间距、圆角、描边、阴影与透明度 |
| Motion Tokens | 定义时长、缓动、位移和缩放；族群引用这些参数定义状态过渡 |
| Primitive | 绘制几何、文字、SVG和背景材质，不感知聊天业务 |
| Component | 按钮、开关、输入框等统一管理交互状态、焦点和可派生项 |
| Composite | 会话条目、气泡、引用胶囊和媒体卡片组合基础控件，负责内部布局 |
| Surface | 面板、弹窗、抽屉和菜单负责容器布局、层级与焦点交接 |
| Feature | 聊天、私聊、群组和媒体提供业务数据、可执行动作与展示权限 |

验收示例：只改按钮族群的悬停时长，检查发送按钮和设置页普通按钮同步变化；发送按钮保留强调色，禁用按钮不触发动作。切换主题后复核相同状态与派生关系。

### 已定 D：分层动效（待实现）

以下为调校起点，最终节奏以实机交互为准。控件族群引用全局动效参数，页面不自行计时。

| 族群 | 表现 | 建议时长 |
|---|---|---|
| 微交互 | 悬停、变色、按下 | 80–150 ms |
| 控件 | 开关、选项、滑块反馈 | 120–200 ms |
| 浮层 | 菜单、提示、弹窗淡入与轻微缩放 | 150–220 ms |
| 导航 | 页面、会话切换与侧栏展开 | 200–300 ms |
| 消息 | 新气泡入场、引用展开、媒体加载 | 180–280 ms |
| 容器 | 面板开合、紧凑与展开切换 | 250–350 ms |
| 直接操作 | 拖动、滚动、调整分栏 | 跟手，释放后按需使用惯性 |

统一按时间推进，支持缓动、弹簧、惯性与全局倍率。过渡可中断，从当前可见状态反向或转向新目标。区分布局变化与纯绘制变换，命中、裁剪跟随可见位置。输入和发送不等待动画结束。关闭动画时立即到达目标状态，保留直接操作反馈。

验收：不同帧率下对照过渡耗时；开合中连续反向、切换会话后立即输入、拖动分栏后点击移动中的控件，检查无跳变、误触或吞键。过渡中关闭动画，检查最终布局、焦点和命中一致。

### 已定 D：消息生命周期动效（待实现）

自己的新气泡从右下轻移、淡入并舒展，收到的从左下轻移淡入。贴底时已有气泡平滑让位；阅读历史时保留阅读锚点，历史加载与滚回可见区不播入场。图片由占位平滑过渡到实测尺寸，引用跳转后短暂高亮目标。收到有效撤回事件时内容淡出、气泡收束；此处仅定义表现，不新增撤回协议。

消息身份独立于文本和列表位置。能可靠关联的回显原地更新同一气泡，不重复入场。突发消息合并布局过渡，不合并消息、不排队等待动画。验收覆盖连续同文、延迟回显、切换会话、历史前插、图片晚到及关闭动效。

## 已定 D：消息状态与回显（待实现）

公聊、私聊、群聊共用状态模型，按渠道分别识别回显和失败反馈。网络消息本地提交后立即显示 PENDING，短暂等待期间不打扰用户。可靠关联服务端回显后原地更新为 CONFIRMED，不代表对方已读。超时转为 UNCONFIRMED，保留气泡并允许查看状态；只有明确关联的失败反馈才标 FAILED，显示失败图标与原因。LOCAL 仅用于本地消息，不参与回显追踪。

验收覆盖连续同文、交错私聊不同对象、回显乱序或缺失、明确拒绝、本地消息及切服。确认不跨会话误认，超时不报失败。

### 已定 D：原始输入、服务端消息与展示内容（待实现）

Original 仅记录本人实际输入；Received 保留服务端原始富文本、样式与交互；Display 是派生展示结果。可靠关联回显后以服务端实际正文为准，保留过滤、替换与颜色。仅在可靠拆分时将称号、频道移入身份与频道区域；拆分不确定时完整展示服务端消息。消息详情区分来源。

引用、转发及其他对外输出不得回退到本地原始输入，也不能借展示缓存带出过滤前内容。验收用服务端替换正文、未知前缀、可点击富文本分别核对气泡、详情与实际外发内容。迁移时检查 Forge 1.20.1 的 ChatBubbleScreen 引用取值和 HistoryStore 序列化：两者当前都读消息 content，需分别明确取值来源。

### 已定 D：原始输入保留策略（待实现）

Original 默认仅在当前游戏会话内保留，会话结束清除。玩家主动开启后才允许随本地聊天记录保存，在详情中按来源查看。关闭时不得借待确认气泡、展示缓存或索引变相落盘。此开关不改变服务端回显的正常保存规则或引用、转发权限。普通复制、翻译与默认搜索取展示正文。敏感命令（如 /login、/register）在进入 EC 消息存储模型前排除，开启持久化也不例外。

验收：用被服务端替换的测试原文分别检查默认和开启状态下的历史文件、索引及重启后详情；另测未收到回显、敏感命令及切服。关闭开关后如何处理此前已保存的原文另定。

### 已定 A：继续使用 JSONL（待实现）

3.0 聊天记录仍以 JSONL 为主存储，保留 2.x JSONL 与旧 TSV 读取兼容。文件组织已定 A，归属已定 C：按账号 UUID 和规范化服务器地址（含端口）生成不暴露地址的文件名，每账号每服一个文件，公聊、私聊和群聊共用。单人世界按账号和存档目录标识隔离。验收同服换号、同地址不同端口和同名存档。加载策略另定。Forge 2.x 保存时复制内存消息列表，后台写临时文件再替换历史文件。若改为分页加载，保存时不得用已加载的局部消息覆盖完整历史。

迁移注意：Forge 2.x 的 ChatBubbleClientListener 使用 MP: 加服务器列表显示名、SP: 加世界名称作为历史键，HistoryStore 根据该键生成 .json 文件名。验收须覆盖同名不同服、同服改名，不能仅凭显示名把旧私聊自动归给某个服务器。

验收覆盖旧记录读取、富文本与消息身份往返、清空后旧异步任务不写回、写入中断后可恢复，以及切服时记录隔离。

## 视觉与文字

已确认首版草图方向（见同目录 ui-sketch.html）：聊天背景与顶栏为半透明磨砂层；输入框四周留空，独立浮在聊天背景上，不铺通栏底板。消息列表滚动到底时最后一条完整露出。常规宽度下展开侧栏同时显示最左侧窄导航与会话列表，收起后保留同一聊天区、顶栏和输入框。

已定 A+D：现代平滑面板、Tabler SVG，保留 2.x 可识别的气泡、主题和布局特征。以下文字方案待验证。

Forge 1.20.1 的 ChatBubbleScreen 创建 EditBox 并经 renderables 绘制；原版控件调用默认带投影的 drawString。当前三端浅色输入使用 textSecondary（#5A5A45），不是主色 #2D2D1F。Forge ChatMessageRenderer 的 renderLineWithClicks 已显式关投影，富文本样式颜色需单独核对。

建议按场景分开控制字色、字形投影与背景板。浅色普通输入优先试主色无投影，提示用次级色。保留原版字体、编辑状态与命令格式化；有开关的版本用控件接口，旧版仅调整 EC 输入控件的绘制调用，核对光标宽度、横滚、选区、IME 和建议框位置。不全局改字体，不改写原始消息样式。对照原版资源和自定义字体，分别截图输入中、发送后及 HUD，确认没有双重绘制。

### 已定 B：服务器富文本智能对比度（待实现）

EC 气泡默认开启，提供关闭开关。按每段显式文字颜色与所在气泡实际背景判断。对比足够时保留原色；不足时仅在显示时尽量少地调明度，保留色相、渐变关系与不同标识间的区别。关闭后恢复原色。无显式色的正文仍用主题文字色。原版聊天框不受影响。

Forge 接入参考 ChatMessageRenderer：将己方或对方的背景传到 renderLineWithClicks，普通显示与带交互样式的绘制路径使用同一策略，选区配色优先。不能改写原消息、历史、复制内容、点击与悬停事件。换主题、气泡背景或开关时从原色重新计算，避免累积变色。

验收：浅底白字、黄字和深底黑字可辨；高对比色不变；检查渐变昵称、链接、选区、深浅主题往返与开关还原。半透明气泡需验证实际合成背景，不能直接把底色当作不透明色。对比阈值与半透明取色方案尚未确定。

## 已定 B：完整主题引擎，外观预设后续接入

本期保留经典深色与米黄浅色，支持自定义主题、独立 JSON 导入导出和实时预览。组件继承语义颜色、强调色、圆角、描边、透明度与阴影；文字智能对比度也覆盖自定义主题。升级时核对现有 THEME、己方及对方气泡色等个性化设置，不能把用户自定义值当默认值覆盖。

参考 AC 的 ThemeService、AppearancePresetStore.Snapshot 与 AppearancePresetPreview：主题定义负责视觉参数，预览读取草稿，确认后才应用，取消恢复原样。主题 JSON 记录格式版本；导入先检查版本、类型、取值范围，失败说明字段并保持当前主题。导出后重导应得到一致外观，不带私聊、历史和服务器设置。

后续按 AC 的体验做外观预设管理，复用同一份外观数据和预览逻辑。预设可保存静态壁纸及其显示参数，或明确记录无壁纸。部件选择不自动纳入本期，不预设两款 Mod 文件互通。

## 已定 D：3.0 静态壁纸，预留动态背景（待实现）

首版支持纯色、半透明、游戏画面模糊，以及本地静态图片导入、裁剪、缩放、定位、亮度、遮罩和壁纸模糊。预览与实际界面共用构图计算。文字对比度以壁纸、遮罩和气泡合成后的背景为准。

参考 AC 的 WallpaperStore、WallpaperComposition、CardBackdrop：将图片来源、构图参数与绘制分开。为动态壁纸和 GLSL 程序化背景预留绘制及资源释放接口，首版不启动动态更新。导入时校验图像格式、尺寸与解码结果，失败保留原配置并说明原因。验收覆盖切换比例、预览取消、重启恢复、图片损坏和资源重载。

## 已定 C：自适应双形态（待实现）

紧凑模式延续 2.x 气泡面板，方便游戏中快速交流；展开模式为会话管理、群聊、历史和媒体提供完整界面。两种形态共享组件与会话状态，可用空间变化时重排布局。

入口已定 B：关闭聊天时记住当前形态，下次按 T 恢复。分别验证紧凑和展开两种形态关闭后重新打开的结果。

首次形态已定 D：已有 3.0 形态记录时优先恢复；否则新用户展开，2.x 升级用户原先开启全屏则展开，其余紧凑。Forge / NeoForge 读取旧配置 panel_fullscreen，Fabric 对应 panelFullscreen。须在生成默认配置前识别旧配置是否存在，避免将新用户误判为关闭全屏的老用户。验收覆盖上述三种首次启动，以及切换后重启不被旧配置覆盖。

切换视为同一界面重排，保留当前会话、草稿、引用、焦点和选区。贴底时继续贴底；阅读历史时按首条可见消息的稳定标识与相对视口的偏移恢复，避免换行后直接沿用旧滚动值。实机验证窗口缩放、GUI 比例变化、中文组词中切换、长消息重排和图片晚到。

### 已定 B+D：展开模式采用自适应三栏（待实现）

外层沿用 EC 2.x 左侧停靠布局，整体贴屏幕左缘、纵向占满，向右展开。功能导航栏在最左侧，三栏在面板内部重排。以面板实际可用宽度判断折叠。

按面板可用逻辑宽度布局。宽屏并列显示功能导航栏、会话列表和聊天区；中屏收起独立导航栏，保留会话列表和聊天区；窄屏保留聊天区，通过抽屉访问会话列表。折叠后仍须能访问各导航功能。具体导航项另定。

窄屏仍是展开模式。调整窗口或 EC 缩放不改写形态记忆。验收时从三栏缩到单栏再放宽，检查导航可达、草稿、当前会话和阅读位置，确认重开后仍为展开模式。

### 已定 D：全局逻辑尺寸与独立缩放（待实现）

每逻辑单位对应的像素数 = 实际渲染目标高度 / 1080 × EC 用户缩放倍率。面板宽度、字号、图标、间距、圆角、描边和动效距离统一用逻辑单位。面板纵向填满视口，默认宽度不随宽屏额外拉伸；空间不足才约束宽度并折叠。Minecraft GUI 缩放仅用于平台坐标换算，不二次放大 EC。

绘制、裁剪、命中和拖动共用变换及其逆变换。最终绘制阶段做像素对齐。固定内容、形态与 EC 倍率，对照 720p、1080p、1440p、2160p 及 3440×1440、5120×1440：截图等高左对齐后，在未触发折叠时面板、字号、间距应基本重合。另测切换原版 GUI 倍率后的命中与裁剪，以及非整数倍率下原版字体和SVG的清晰度。

### 已定 D：面板宽度（待实现）

紧凑和展开分别提供窄、标准、宽预设，允许拖动右边缘自由调整、恢复当前形态的默认宽度。两种形态各自保存偏好逻辑宽度，切换形态或重启后恢复。窗口过窄时仅约束实际显示宽度，不覆盖偏好；空间恢复后自动还原。

验收：两种形态分别选预设和拖动，切换并重启后核对各自宽度；缩窄窗口再放宽、跨分辨率切换后核对逻辑宽度；恢复其中一种的默认值，确认另一种不变。

### 已定 D：展开模式内部栏位（待实现）

功能导航栏显示时固定逻辑宽度。会话列表与聊天区使用通用 SplitPane：分隔线有悬停反馈，拖动时按两侧尺寸约束实时重排，双击恢复默认分栏宽度。会话列表可手动折叠为头像栏，展开时恢复上次宽度，折叠和展开遵循全局动效设置。

分栏宽度和手动折叠偏好独立于外层面板宽度保存。空间不足时自动折叠，窄屏沿用会话抽屉；空间恢复后回到玩家选择的列表或头像栏。验收覆盖拖动到两侧边界、双击复位、手动与自动折叠交替、重启恢复，确认不改变外层面板宽度。

## 验收清单（待执行）

1. 布局：长中英文、窄屏、缩放，检查画点同源、裁剪交集、开合反向、零动画。
2. 消息：连续同文、历史前插、图片晚到、切服、字体重载、反复开关。记录重测条数、可见区绘制数、视口偏移与帧耗时分布，同场景对照 2.5.0。
3. 实机：中文候选选词、Tab/Shift+Tab、Esc 逐层返回、拖选、引用跳转、弹窗防穿透、HUD 共存。对照截图与动效关键帧，先现有三端再补八端，未测不外推。
4. 独立处理服务端私聊引用广播：双方和无关第三端对照，确认第三端未收到引用作者、正文或关联数据。行为变更后独审真实接线和回归证据。


## Chat screen interaction contract (3.0)

ComposerLayout owns GUI bounds. Use half-open boxes for both painting and hits. Header and composer controls share axes 18 units from the left and 20 from the right. Both titles share y=12; search and the public channel button share y=37 at normal heights. Menus and the composer use a 6-unit inset from the conversation edge. Keep text and bubbles on the same leading axis.

UiFeedback belongs to one screen. Sample one monotonic clock per frame. TOOL (icons), ACTION (buttons) and ROW (list entries) enter in 90 ms and exit in 120 ms. FIELD (search) uses 100/140 ms. SURFACE uses the popup tokens. Control emphasis eases out quadratically from its current value on reversal. A selected row keeps its selection color. For toolbar controls a 100 ms press overrides hover, then active, then idle. No state moves hit boxes. With motion off, settle immediately and omit the press pulse.

Use the shared GLSL box contour for filled surfaces and flat bubbles. Floating panels alone receive the short lower shadow; keep circles and capsules circular. Blur the visible chat and sidebar together before painting foreground content. Keep the dock and its rail on their own theme surfaces. The title sits on the moving center shell. Extend the conversation, image and tint to the bottom of the viewport. The toolbar sits 4 units above the single-line input; only a reply extends its surface. Derive crop preview bounds from the same conversation layout. Draw neither a vertical seam nor a rule below the title. Preserve the theme alpha when fading floating surfaces and scrollbar thumbs.

UiViewport converts physical pixels to design units. New configurations use 200% (4 px per unit); preserve valid saved scales from 75% to 200%. Use the last painted panel transform for hover, drag and clicks. Keep the scroll thumb, drag bounds and message clip below the same tabs, mode indicator and stacked notices. A single notification may borrow the clock slot only if the title and both controls fit.

Derive control states from ChatBubbleTheme.Colors. Each preset supplies canvas, ink and accent. The rail is darkest; the list and title share one chrome pass. The canvas hosts messages, buttons, input and quotes. Configuration frames, menus and dialogs use the raised surface. Selection and focus use the preset accent, never the warning color. The legacy default bubble values are theme defaults; non-default RGB overrides remain literal. Show the resolved fill and contrast-corrected ink in both previews and swatches. Keep white send icons legible against accentFill and derive dangerText against the actual surface (4.5:1 minimum). DesktopLabels resolves emoji clusters against the active Modern UI resources first, then the bundled Twemoji images, then font fallback. Reload invalidates the resource index and cached labels.

Conversation cards and search use the same neutral field base, surface radius and edge treatment. Hover moves toward primary ink; selected hover moves toward the accent. Preserve the original selection when pressing until release, even though switching happens on mouse down. Navigation without a card has no resting fill. Popup rows derive their neutral hover from the raised surface. Give selected rows a persistent fill independent of hover animation. Keep text selection separate from card selection. Use the same gap for drawing, scrolling and hit testing.

Transparency is independent of theme and panel opacity. DEFAULT preserves the source material. At the standard 80% panel setting, HALF uses a 96% rail, 82% list/header and 90% composite conversation. FULL uses an 89% rail, 72% list/header, 80% conversation and 90% controls. DEFAULT uses an opaque rail and a 235/255 shell. Chat cards (player search, conversation rows and composer) use card_opacity independently, 70–100%, default 90%. Apply it only to the surface, never text, icons, portraits or bubbles. Compute the conversation layer from the shell beneath it. Both sides share a four-unit avatar gap and an eleven-unit name row. Keep floating menus at 99% / 96% to mask text below them. Preserve label, glyph, swatch and media opacity. Restore the previous glass scope on screen exit, including nested previews.

Kawase captures the visible background every frame at half resolution, then samples the center and four diagonals at 2, 3.5, 5, 6.5 and 8 physical pixels at 100%. Scale offsets from 0 to 300%; zero bypasses capture. Clamp taps to the captured area and repeat its edge before bilinear upsampling. Reuse both scratch buffers while the dock moves. On shader or framebuffer failure, log once and leave the scene unblurred until resource reload.
