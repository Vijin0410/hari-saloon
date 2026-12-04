# 前端架构与文件导读

核对日期：2026-12-02。本文以当前工作区的代码和 `package-lock.json` 为准，包含尚未提交的文件，不代表已发布版本。

这份文档面向需要自己维护项目、但还不熟悉前端的人。先看前五节，理解一条页面调用链，再按后面的文件索引查具体职责。无需先背下所有文件名。

## 1. 当前前端是什么

这是一个 **React 单页管理后台（SPA）**，代码采用 **Pages + Features + Shared** 的分层思路，业务围绕会员、收银、商品、财务、系统管理等功能组织。

“单页”指浏览器先加载同一个 HTML 外壳，再由 React Router 根据网址显示不同页面。它不表示系统只有一个业务页面。

当前 `src/` 下有 **150 个文件（含 4 个图片/SVG 资源）**，其中 `pages/` 有 **27 个页面文件**，`features/` 有 **11 个业务域**。这些目录共同构成一个前端应用。

```text
浏览器界面
  React + React Router
        ↓
页面 pages / 业务 features
        ↓
接口模块 shared/api/modules
        ↓
统一 Axios client
        ↓ HTTP
Spring Boot 后端
        ↓
数据库、权限校验、业务事务等后端能力
```

前端负责展示、交互、表单校验与请求后端。数据库读写、最终权限判定、支付结果和最终业务计算仍应以后端为准。

## 2. 实际使用的技术

下面的版本取自锁文件，是项目锁定的版本，不是对这些技术“官网最新版”的判断。`package.json` 中的 `^`、`~` 表示允许的版本范围，可能与锁定的小版本不同。

| 技术 | 锁定版本 | 在本项目中做什么 | 对应入口 |
| --- | --- | --- | --- |
| React / React DOM | 19.2.8 | 把组件渲染成页面，随状态变化更新界面 | `src/main.tsx`、各 `.tsx` 文件 |
| TypeScript | 6.0.3 | 开发时检查字段、参数、组件属性的类型 | `tsconfig*.json`、各 `.ts/.tsx` 文件 |
| Vite | 8.1.5 | 启动开发服务器、热更新、打包生产文件 | `vite.config.ts` |
| React Router DOM | 7.18.1 | 根据网址选择页面，处理登录与权限守卫 | `src/router/` |
| Zustand | 5.0.14 | 保存跨页面共享的登录、主题、租户等状态 | `src/store/` |
| Axios | 1.18.1 | 向后端发 HTTP 请求，统一附带 token、处理响应 | `src/shared/api/client.ts` |
| Tailwind CSS | 4.3.3 | 用 `className` 中的工具类编写样式 | `src/index.css`、组件的 `className` |
| `@tailwindcss/vite` | 见锁文件 | 让 Vite 处理 Tailwind v4 样式 | `vite.config.ts` |
| React Hook Form | 7.83.0 | 管理表单值、提交、错误状态 | 表单组件中的 `useForm` |
| Zod | 4.4.3 | 定义并执行表单字段校验 | `features/*/model/*Schema*.ts` |
| `@hookform/resolvers` | 5.5.7 | 把 Zod 校验接到 React Hook Form 上 | `zodResolver(schema)` |
| Lucide React | 1.27.0 | 提供搜索、编辑、剪刀等图标组件 | `import { Search } from 'lucide-react'` |
| `clsx` + `tailwind-merge` | 2.1.1 / 3.6.0 | 按条件拼接样式，并合并冲突的 Tailwind 类 | `src/shared/lib/cn.ts` |
| `qrcode` | 1.5.4 | 在浏览器本地把支付链接转换成二维码 | `src/shared/ui/QrCode.tsx` |
| ESLint | 10.8.0 | 静态检查代码、Hooks 等规则 | `eslint.config.js` |
| Prettier | 3.9.6 | 统一引号、缩进、换行等代码格式 | `.prettierrc` |
| Oxlint | 1.76.0 | 已安装并配置的另一套静态检查工具 | `.oxlintrc.json`，当前 npm 脚本未接入 |
| Node 内置测试器 | 随 Node 提供 | 执行订单计价、结算和人员分配等逻辑测试 | `tests/*.test.mjs` |

补充说明：

- 当前通用界面由 `shared/ui` 中的自有组件组成；依赖表没有 Ant Design、MUI 这类整套组件库。
- 当前没有引入 Redux、TanStack Query、Vitest、Next.js。不要按这些框架的教程去寻找本项目的同名结构。
- Vite、TypeScript、ESLint 是开发/构建工具；浏览器业务代码的主体是 React、路由、状态、表单和请求逻辑。
- **当前没有开启 TypeScript 的 `strict` 总开关**：`tsconfig.app.json` 和 `tsconfig.node.json` 都没有设置 `strict: true`，也没有继承开启它的配置。README 和技能规范中的“strict”目前不能当作已经落实的配置。

## 3. 各层目录怎么分工

```text
frontend/
├── index.html                 浏览器先加载的 HTML 外壳
├── package.json               依赖清单和运行命令
├── package-lock.json          锁定依赖的具体版本
├── vite.config.ts             开发服务、代理、别名、插件
├── tsconfig*.json             TypeScript 检查规则
├── public/                    通过 URL 直接访问的静态资源
├── tests/                     目前已有的订单逻辑测试
├── src/
│   ├── main.tsx               把 React 应用挂到 HTML 上
│   ├── App.tsx                组合错误边界、初始化和路由
│   ├── app/                   登录布局、后台布局、全局初始化
│   ├── router/                网址与页面的对应关系、路由守卫
│   ├── pages/                 页面入口；部分页面也包含大量业务代码
│   ├── features/              按业务划分的界面、类型、校验、计算
│   ├── shared/                请求、公共组件、工具、公共 Hooks
│   ├── store/                 跨页面共享状态
│   ├── types/                 通用响应、分页等全局类型
│   ├── assets/                源码侧图片/SVG 资源
│   ├── index.css              Tailwind 入口、主题、基础样式与动画
│   └── vite-env.d.ts          Vite 环境变量的类型声明
├── node_modules/              安装的依赖，不是业务源码
└── dist/                      构建产物，应由构建命令生成
```

### `pages` 与 `features/ui` 为什么同时存在

设计上，`pages` 负责“这个网址展示哪些业务组件”；`features/<业务>/ui` 负责“这个业务如何查询、展示、编辑”。

例如用户管理已经这样分开：

```text
/system/users
  → pages/UserPage.tsx                    5 行，负责挂载业务组件
  → features/system/ui/UserManagement.tsx 查询、列表、表单、操作
```

**但当前并非所有页面都遵守这个拆分。** 例如 `MemberPage.tsx` 有 1551 行，会员列表、表单、详情和部分资产交互仍集中在页面文件里；商品、服务项目、支付配置等页面也直接承载较多业务逻辑。读这些功能时，必须先到对应 `pages` 文件里找。

### `features/model` 是什么

这里的 `model` 表示前端业务的数据定义、校验与计算，不是数据库模型，也不意味着有独立的后端服务。

| 文件命名 | 通俗解释 | 本项目例子 |
| --- | --- | --- |
| `*Types.ts` | 规定数据“长什么样”，例如会员有哪些字段 | `memberTypes.ts` |
| `*Schema.ts` / `*Schemas.ts` | 规定用户输入“什么才算合法” | `memberSchemas.ts` |
| `*Pricing.ts` | 计价计算 | `orderPricing.ts` |
| `*Settlement.ts` | 结算分配与积分抵扣计算 | `orderSettlement.ts` |
| `use*.ts` | 可复用的 React 状态/交互逻辑，通常叫 Hook | `useTenantStoreFilter.ts` |

TypeScript 类型主要在开发/构建时检查，Zod 则会在运行时校验用户输入，二者职责不同。

### 为什么 API 放在 `shared/api/modules`

项目把所有业务的请求函数集中在这里，便于查找 URL、请求方式、参数和返回类型。当前 `features` 内没有另建一套 `api` 目录。

`memberApi.ts` 知道“查询会员该请求什么地址”；`client.ts` 知道“所有请求如何携带登录态、如何拆开统一响应”。这样业务页面无需重复写这些网络细节。

约定的主要调用方向是：

```text
pages → features/ui → shared/api/modules → shared/api/client
                   → shared/ui、shared/hooks、shared/lib
                   → 业务 model、全局 store
```

这是职责示意，并不是已经严格隔离的依赖图：部分页面直接调用 API，API 模块也会 `import type` 引用 `features/model` 的类型。应区分运行逻辑依赖与仅用于检查的类型引用。

## 4. 一次页面访问和接口请求如何运行

### 启动流程

```text
npm run dev
  → Vite 读取 vite.config.ts
  → 浏览器加载 index.html
  → index.html 引入 src/main.tsx
  → main.tsx 渲染 App
  → App 组合：ErrorBoundary → AppProviders → RouterProvider
  → router 根据网址选择页面
  → 登录后的页面放进 MainLayout 的 Outlet 插槽
```

- `ErrorBoundary`：组件渲染出错时提供错误页面和刷新入口。
- `AppProviders`：登记全局请求加载条、登录失效回调，启动时同步当前用户。
- `Outlet`：可以理解为布局里“放当前页面的位置”。
- `lazy` + `Suspense`：页面代码按需加载，加载期间显示 `PageLoading`。

### 会员列表的实际调用链

```text
访问 /biz/members
  → router/index.tsx 找到 MemberPage
  → ProtectedRoute 检查有没有 token
  → MainLayout 显示后台框架
  → PermissionRoute 检查 biz:member:list
  → pages/MemberPage.tsx 保存关键字、分页、列表等状态
  → useDebounce 等待搜索输入暂停
  → memberApi.list(...) 发起查询
  → client.ts 发 GET /api/v1/members/page
  → 后端返回 { code: '00000', msg, data }
  → client.ts 取出 data
  → 页面拿到 { list, total }，更新状态并显示列表
```

新增会员时，主要路径是：表单输入 → React Hook Form → Zod 校验 → `memberApi.create(payload)` → `POST /api/v1/members/add` → 成功后关闭表单、重新加载列表。

### 请求层做了什么

`shared/api/client.ts` 统一负责：

1. 使用统一 `baseURL` 和 15 秒超时。
2. 从 `authToken.ts` 取 token，加入 `Authorization: Bearer ...`。
3. 对适用请求附带 `X-Tenant-Id`；切换租户时通过取消信号与版本号隔离旧请求结果。
4. 通知全局请求计数开始/结束，供顶部加载条使用。
5. 识别业务成功码 `00000`，把后端统一响应拆成业务需要的 `data`。
6. 将失败包装成 `ApiError`；遇到代码中约定的登录失效业务码时调用清理登录态的回调。

`client.ts` 没有直接导入 Zustand store；全局回调由 `AppProviders` 注册。这也是 `authToken.ts` 和 store 看起来都涉及 token、却承担不同职责的原因。

### 开发代理与端口

- `vite.config.ts` 配置的开发地址是 `127.0.0.1:5173`；端口被占用时，以 Vite 实际启动输出为准。
- 浏览器请求基础路径默认是 `/api`。
- 普通业务请求：`/api/v1/members/page` 保持路径转发到后端。
- 认证请求：`/api/auth/login` 转发时改写成后端 `/auth/login`。
- **当前端口存在两种默认值**：`.env.example` 写的是后端 `8080`，而 Vite 在没有配置 `VITE_API_PROXY_TARGET` 时回退到 `8081`。复制 `.env.example` 后按其中的 `8080`；未配置时按 Vite 的 `8081`。应结合后端实际监听端口确认。
- 上述代理定义在 Vite 开发服务器中；生产静态文件部署时需要另外配置接口转发，并支持浏览器路由刷新时回到应用入口。

## 5. 登录、权限、菜单与全局状态

### 登录与菜单

- `/login` 是门店入口，选择租户后输入账号密码。
- `/admin/login` 是平台入口，复用 `LoginForm` 的另一种模式。
- `LoginForm` 调用 `authApi.login()`，再通过 `authApi.me()` 获取用户、角色和权限；需要首次改密时进入强制修改密码流程。
- `ProtectedRoute` 控制是否登录；`PermissionRoute` 控制页面权限；组件中的 `hasPermission` 控制具体操作是否展示。
- **侧栏菜单与页面路由是两层配置**：`MainLayout` 读取后端菜单树，结合权限与前端路径映射生成导航；真正的网址与组件关系仍在 `router/index.tsx` 中静态声明。只在后端加一个菜单，不会自动产生一个新 React 页面。
- 前端的隐藏/跳转改善操作体验，最终访问授权仍需后端校验。

### 四个 store 各自存什么

| 文件 | 保存内容 | 是否持久化 |
| --- | --- | --- |
| `useAuthStore.ts` | token、当前用户、角色/权限判断、登录会话动作 | token 和用户通过 `persist` 保存到本地 |
| `useAppStore.ts` | 明暗主题、全局请求加载计数 | 仅主题持久化 |
| `useTenantStore.ts` | 当前标签页选中的租户，切换时同步请求范围 | 不持久化，刷新或重登后重新选择 |
| `useMemberSettingsStore.ts` | 会员积分功能是否启用、加载错误、刷新动作 | 不持久化，按当前会话和租户刷新 |

列表数据、弹窗开关、搜索条件大多保存在各页面/业务组件的 `useState` 中，通过 `useEffect` 等触发加载。当前没有统一的 TanStack Query 查询缓存层。会员积分开关属于多个页面共用的能力配置，所以保存在单独 store 中。

## 6. 配置、工具与非业务目录逐项说明

| 文件/目录 | 意义 | 通常什么时候查看 |
| --- | --- | --- |
| [package.json](package.json) | 项目依赖和 `dev/build/lint/format` 等命令 | 查技术选型、运行命令、加依赖 |
| [package-lock.json](package-lock.json) | npm 锁定的依赖版本及依赖关系 | 排查安装版本；通常交给 npm 更新 |
| [index.html](index.html) | 包含 `#root` 和入口脚本的 HTML 外壳 | 改网页标题、favicon、HTML 元信息 |
| [vite.config.ts](vite.config.ts) | React/Tailwind 插件、`@` 别名、端口、开发代理 | 调后端地址、代理、构建配置 |
| [tsconfig.json](tsconfig.json) | 组织应用和构建配置的 TypeScript 子项目 | 理解 `tsc -b` 检查范围 |
| [tsconfig.app.json](tsconfig.app.json) | `src` 浏览器代码的类型检查、JSX、路径别名配置 | 调整前端类型检查规则 |
| [tsconfig.node.json](tsconfig.node.json) | `vite.config.ts` 等 Node 侧配置的类型检查 | 调整构建配置的类型环境 |
| [eslint.config.js](eslint.config.js) | ESLint Flat Config，包含 TypeScript、Hooks、热更新等规则 | 查静态检查报错 |
| [.oxlintrc.json](.oxlintrc.json) | Oxlint 配置；当前 `npm run lint` 并不运行它 | 确认两套检查工具的实际使用关系 |
| [.prettierrc](.prettierrc) | 单引号、分号、尾逗号、行宽等格式规则 | 调整代码格式 |
| [.env.example](.env.example) | 前端环境变量示例 | 配置 API 基础路径和开发代理目标 |
| [.gitignore](.gitignore) | 前端目录的 Git 忽略规则 | 查哪些本地产物不提交 |
| [README.md](README.md) | 原有前端使用说明；部分功能清单和配置描述已滞后 | 启动参考，需结合实际代码核对 |
| [ARCHITECTURE.md](ARCHITECTURE.md) | 本文，解释当前架构与文件职责 | 查结构、调用流程、改动入口 |
| [tests/orderPricing.test.mjs](tests/orderPricing.test.mjs) | 订单单价、折扣、金额精度以及相关表单校验测试 | 改计价规则后检查 |
| [tests/orderSettlement.test.mjs](tests/orderSettlement.test.mjs) | 积分抵扣、组合支付、人员分配与相关校验测试 | 改结算/人员规则后检查 |
| `node_modules/` | npm 安装的第三方依赖 | 日常不直接修改 |
| `dist/` | `npm run build` 输出的生产静态文件 | 部署、检查构建产物；不作为源码编辑 |

`@/` 表示 `src/`，例如 `@/shared/ui/Button` 就是 `src/shared/ui/Button.tsx`。这个别名同时配置在 Vite 与 TypeScript 中。

文件后缀速记：`.tsx` 通常包含 React 界面；`.ts` 通常是类型、工具、请求或业务逻辑；`.d.ts` 主要声明类型；`.mjs` 是这里测试文件采用的 JavaScript 模块格式。

## 7. `src` 文件逐项索引

下面按目录列出核对时 `src/` 下的全部 150 个文件。修改某一业务时先查相关行，无需从入口到结尾通读全部代码。

### 7.1 应用入口与布局（8 个文件）

| 文件 | 职责 |
| --- | --- |
| [main.tsx](src/main.tsx) | 引入全局样式，在 `StrictMode` 中将 `App` 挂到 `#root` |
| [App.tsx](src/App.tsx) | 组合错误边界、全局初始化与路由提供器 |
| [index.css](src/index.css) | Tailwind v4 入口、品牌/状态颜色、字体、暗色基础样式和动画 |
| [vite-env.d.ts](src/vite-env.d.ts) | 声明 Vite 环境变量类型，帮助编辑器和 TypeScript 检查 |
| [app/ErrorBoundary.tsx](src/app/ErrorBoundary.tsx) | 捕获组件渲染错误，展示刷新恢复界面 |
| [app/providers/AppProviders.tsx](src/app/providers/AppProviders.tsx) | 注册请求计数、登录失效处理，启动时同步当前用户，显示全局加载条 |
| [app/layouts/MainLayout.tsx](src/app/layouts/MainLayout.tsx) | 登录后的后台框架、后端菜单转侧栏、主题/退出、租户切换和内容插槽 |
| [app/layouts/AuthLayout.tsx](src/app/layouts/AuthLayout.tsx) | 登录页框架、品牌插画、门店/平台入口和主题切换 |

### 7.2 路由（3 个文件）

| 文件 | 职责 |
| --- | --- |
| [router/index.tsx](src/router/index.tsx) | `createBrowserRouter` 路由表、页面懒加载、页面权限绑定和错误页 |
| [router/ProtectedRoute.tsx](src/router/ProtectedRoute.tsx) | 检查 token，没有登录时跳转登录页 |
| [router/PermissionRoute.tsx](src/router/PermissionRoute.tsx) | 检查指定权限，无权限跳转 `/forbidden` |

### 7.3 页面（27 个文件）

| 文件 | 网址 | 职责/实际代码位置 |
| --- | --- | --- |
| [pages/LoginPage.tsx](src/pages/LoginPage.tsx) | `/login` | 挂载门店模式的登录表单 |
| [pages/AdminLoginPage.tsx](src/pages/AdminLoginPage.tsx) | `/admin/login` | 挂载平台模式的登录表单 |
| [pages/HomePage.tsx](src/pages/HomePage.tsx) | `/` | 挂载 `SalonDashboard` 工作台 |
| [pages/UserPage.tsx](src/pages/UserPage.tsx) | `/system/users` | 用户管理入口，主体在 `UserManagement` |
| [pages/RolePage.tsx](src/pages/RolePage.tsx) | `/system/roles` | 角色管理入口，主体在 `RoleManagement` |
| [pages/MenuPage.tsx](src/pages/MenuPage.tsx) | `/system/menus` | 菜单管理入口，主体在 `MenuManagement` |
| [pages/DeptPage.tsx](src/pages/DeptPage.tsx) | `/system/dept` | 部门树、部门表单与管理操作，业务主要在本文件 |
| [pages/DictPage.tsx](src/pages/DictPage.tsx) | `/system/dicts` | 字典管理入口，主体在 `DictManagement` |
| [pages/TenantPage.tsx](src/pages/TenantPage.tsx) | `/system/tenants` | 租户列表、开通与管理操作，业务主要在本文件 |
| [pages/StorePage.tsx](src/pages/StorePage.tsx) | `/biz/stores` | 门店列表、表单、负责人等管理，业务主要在本文件 |
| [pages/MemberPage.tsx](src/pages/MemberPage.tsx) | `/biz/members` | 会员查询、档案、表单、标签及资产相关交互，业务大量集中在本文件 |
| [pages/MemberLevelPage.tsx](src/pages/MemberLevelPage.tsx) | `/biz/members/level` | 常规/活动会员等级、权益配置和卡面预览 |
| [pages/MemberTagPage.tsx](src/pages/MemberTagPage.tsx) | `/biz/members/tag` | 会员标签列表、表单与管理 |
| [pages/MemberSettingsPage.tsx](src/pages/MemberSettingsPage.tsx) | `/biz/member-settings` | 会员设置入口，主体在 `MemberSettingsPanel` |
| [pages/ServiceCategoryPage.tsx](src/pages/ServiceCategoryPage.tsx) | `/biz/service-categories` | 将服务分类 API、权限等传给公共 `CategoryPage` |
| [pages/ServiceItemPage.tsx](src/pages/ServiceItemPage.tsx) | `/biz/services` | 服务项目查询、表单、详情与管理 |
| [pages/GoodsCategoryPage.tsx](src/pages/GoodsCategoryPage.tsx) | `/biz/goods-categories` | 将商品分类 API、权限等传给公共 `CategoryPage` |
| [pages/GoodsPage.tsx](src/pages/GoodsPage.tsx) | `/biz/goods` | 商品查询、表单、详情与管理 |
| [pages/CashierPage.tsx](src/pages/CashierPage.tsx) | `/biz/cashier` | 组合收银台与订单记录两个视图 |
| [pages/RechargeRecordPage.tsx](src/pages/RechargeRecordPage.tsx) | `/biz/recharges` | 充值记录、详情以及退卡/充值撤销入口 |
| [pages/RechargeActivityPage.tsx](src/pages/RechargeActivityPage.tsx) | `/biz/recharge-activities` | 充值活动查询、适用范围及表单管理 |
| [pages/PayConfigPage.tsx](src/pages/PayConfigPage.tsx) | `/biz/pay-config` | 支付渠道配置、文件上传和验参结果展示 |
| [pages/FinancePage.tsx](src/pages/FinancePage.tsx) | `/biz/finance` | 财务工作区入口，复用 `FinanceWorkspace` |
| [pages/ReportsPage.tsx](src/pages/ReportsPage.tsx) | `/biz/reports` | 将 `FinanceWorkspace` 设为报表模式 |
| [pages/CommissionPage.tsx](src/pages/CommissionPage.tsx) | `/finance/commissions` | 员工绩效入口，主体在 `CommissionWorkspace` |
| [pages/ForbiddenPage.tsx](src/pages/ForbiddenPage.tsx) | `/forbidden` | 无权限提示页 |
| [pages/NotFoundPage.tsx](src/pages/NotFoundPage.tsx) | `*`，同时用于路由错误展示 | 路径不存在/路由错误时的兜底页面 |

### 7.4 业务模块（61 个文件）

#### `features/auth`：登录认证

| 文件 | 职责 |
| --- | --- |
| [features/auth/index.ts](src/features/auth/index.ts) | 统一导出登录表单和常用认证类型，是该业务域的快捷导入入口 |
| [features/auth/model/authTypes.ts](src/features/auth/model/authTypes.ts) | 登录入参、登录返回、当前用户和改密等类型 |
| [features/auth/model/loginSchema.ts](src/features/auth/model/loginSchema.ts) | 登录与改密码的 Zod 校验规则 |
| [features/auth/ui/LoginForm.tsx](src/features/auth/ui/LoginForm.tsx) | 门店/平台两种登录、租户选择、提交与首次改密流程 |

#### `features/system`：系统管理与租户/门店筛选

| 文件 | 职责 |
| --- | --- |
| [features/system/model/systemTypes.ts](src/features/system/model/systemTypes.ts) | 用户、角色、菜单、部门、租户、门店等数据类型和常量 |
| [features/system/model/systemSchemas.ts](src/features/system/model/systemSchemas.ts) | 系统管理相关表单的校验规则 |
| [features/system/model/dictTypes.ts](src/features/system/model/dictTypes.ts) | 字典类型、字典项、字典选项等数据类型 |
| [features/system/model/dictSchemas.ts](src/features/system/model/dictSchemas.ts) | 字典类型与字典项表单的校验规则 |
| [features/system/model/useTenantStoreFilter.ts](src/features/system/model/useTenantStoreFilter.ts) | 复用租户/门店筛选、门店下拉加载与按角色生成查询条件的逻辑 |
| [features/system/ui/UserManagement.tsx](src/features/system/ui/UserManagement.tsx) | 用户列表、查询、新增/编辑、删除、启停等业务界面 |
| [features/system/ui/RoleManagement.tsx](src/features/system/ui/RoleManagement.tsx) | 角色管理及菜单权限分配界面 |
| [features/system/ui/MenuManagement.tsx](src/features/system/ui/MenuManagement.tsx) | 菜单树、表单、权限标识与元信息管理 |
| [features/system/ui/DictManagement.tsx](src/features/system/ui/DictManagement.tsx) | 左侧字典类型、右侧字典项的管理工作区 |
| [features/system/ui/TenantSwitcher.tsx](src/features/system/ui/TenantSwitcher.tsx) | 系统管理员的全局租户切换入口 |

#### `features/member`：会员与会员权益展示

| 文件 | 职责 |
| --- | --- |
| [features/member/model/memberTypes.ts](src/features/member/model/memberTypes.ts) | 会员、等级、标签、档案、余额、积分和相关请求/返回类型 |
| [features/member/model/memberSchemas.ts](src/features/member/model/memberSchemas.ts) | 会员、会员等级、会员标签的表单校验 |
| [features/member/model/memberSettingsSchemas.ts](src/features/member/model/memberSettingsSchemas.ts) | 会员积分开关设置的表单校验 |
| [features/member/model/memberCardTemplates.ts](src/features/member/model/memberCardTemplates.ts) | 内置会员卡面标识、背景与模板选择逻辑 |
| [features/member/ui/MemberCardTemplatePicker.tsx](src/features/member/ui/MemberCardTemplatePicker.tsx) | 会员卡面模板选择器 |
| [features/member/ui/MemberLevelCard.tsx](src/features/member/ui/MemberLevelCard.tsx) | 会员卡面展示，供等级、表单预览、会员档案复用 |
| [features/member/ui/MemberLevelOptions.tsx](src/features/member/ui/MemberLevelOptions.tsx) | 表单/筛选中按常规、活动等分组的会员等级选项 |
| [features/member/ui/MemberLevelTile.tsx](src/features/member/ui/MemberLevelTile.tsx) | 等级列表中的权益卡片 |
| [features/member/ui/MemberSettingsPanel.tsx](src/features/member/ui/MemberSettingsPanel.tsx) | 积分功能设置和停用过渡提示界面 |
| [features/member/ui/RechargeDialog.tsx](src/features/member/ui/RechargeDialog.tsx) | 从会员档案发起充值、选择活动/支付方式等交互 |

会员主列表、详情和编辑的很多代码目前仍位于 `pages/MemberPage.tsx`，不在本目录中。

#### `features/order`：收银、订单、结算、退款

| 文件 | 职责 |
| --- | --- |
| [features/order/model/orderTypes.ts](src/features/order/model/orderTypes.ts) | 订单、明细、支付、退款、人员变更、状态等类型和常量 |
| [features/order/model/orderSchemas.ts](src/features/order/model/orderSchemas.ts) | 价格、支付、人员分配/更正、退款等表单校验 |
| [features/order/model/orderPricing.ts](src/features/order/model/orderPricing.ts) | 明细小计、折扣及订单金额的本地预计算 |
| [features/order/model/orderSettlement.ts](src/features/order/model/orderSettlement.ts) | 金额转分、积分可抵扣上限、组合支付分配/重新分配等计算 |
| [features/order/model/orderStaff.ts](src/features/order/model/orderStaff.ts) | 默认服务人员、助理、批量分配、更正值和人员校验逻辑 |
| [features/order/ui/CashierWorkbench.tsx](src/features/order/ui/CashierWorkbench.tsx) | 选门店/会员、添加服务/商品、人员分配、挂单和结算的主工作区 |
| [features/order/ui/CashierPendingOrders.tsx](src/features/order/ui/CashierPendingOrders.tsx) | 挂单列表、分页、刷新、取单、取消及过期隐藏 |
| [features/order/ui/OrderRecords.tsx](src/features/order/ui/OrderRecords.tsx) | 订单记录的查询、列表和详情/退款入口 |
| [features/order/ui/OrderDetailDrawer.tsx](src/features/order/ui/OrderDetailDrawer.tsx) | 订单金额、明细、支付及退款记录的详情抽屉 |
| [features/order/ui/OrderPayDialog.tsx](src/features/order/ui/OrderPayDialog.tsx) | 结算弹窗、组合支付、积分抵扣和扫码支付等交互 |
| [features/order/ui/OrderRefundDialog.tsx](src/features/order/ui/OrderRefundDialog.tsx) | 订单退款预览、确认与相关状态展示 |
| [features/order/ui/OrderStaffBatchDialog.tsx](src/features/order/ui/OrderStaffBatchDialog.tsx) | 批量设置本单明细的服务人员与助理 |
| [features/order/ui/OrderStaffCorrectionDialog.tsx](src/features/order/ui/OrderStaffCorrectionDialog.tsx) | 已结算订单的人员更正、原因填写与提交 |

#### `features/recharge`：充值活动与充值退款

| 文件 | 职责 |
| --- | --- |
| [features/recharge/model/rechargeTypes.ts](src/features/recharge/model/rechargeTypes.ts) | 充值活动、充值订单、支付/退款等类型和状态常量 |
| [features/recharge/model/rechargeSchemas.ts](src/features/recharge/model/rechargeSchemas.ts) | 充值活动表单校验 |
| [features/recharge/model/rechargeRefundSchemas.ts](src/features/recharge/model/rechargeRefundSchemas.ts) | 充值退款、线下凭证等表单校验 |
| [features/recharge/ui/RechargeRefundDrawer.tsx](src/features/recharge/ui/RechargeRefundDrawer.tsx) | 退卡/充值撤销预览、退款发起、记录与线下凭证确认 |

充值记录与充值活动主页面分别在 `pages/RechargeRecordPage.tsx`、`pages/RechargeActivityPage.tsx`。

#### `features/service`、`features/goods`、`features/pay-config`

| 文件 | 职责 |
| --- | --- |
| [features/service/model/serviceTypes.ts](src/features/service/model/serviceTypes.ts) | 服务分类、服务项目、下拉选项、查询/表单类型 |
| [features/service/model/serviceSchemas.ts](src/features/service/model/serviceSchemas.ts) | 服务项目等表单校验 |
| [features/goods/model/goodsTypes.ts](src/features/goods/model/goodsTypes.ts) | 商品分类、商品、下拉选项、查询/表单类型 |
| [features/goods/model/goodsSchemas.ts](src/features/goods/model/goodsSchemas.ts) | 商品表单校验 |
| [features/pay-config/model/payConfigTypes.ts](src/features/pay-config/model/payConfigTypes.ts) | 支付渠道、结算类型、配置状态、配置表单/详情等类型 |
| [features/pay-config/model/payConfigSchemas.ts](src/features/pay-config/model/payConfigSchemas.ts) | 根据新增/编辑场景构建支付配置校验规则 |

这三个业务域目前主要把类型/校验拆到了 `features`，主界面仍在 `pages` 中；服务/商品分类复用 `shared/ui/CategoryPage.tsx`。

#### `features/finance`：财务、报表、对账与日结

| 文件 | 职责 |
| --- | --- |
| [features/finance/model/financeTypes.ts](src/features/finance/model/financeTypes.ts) | 财务查询、汇总、趋势、排行、流水、日结等数据类型 |
| [features/finance/model/financeSchemas.ts](src/features/finance/model/financeSchemas.ts) | 日期/月份/年份范围工具和财务筛选、日结表单校验 |
| [features/finance/model/reconciliationTypes.ts](src/features/finance/model/reconciliationTypes.ts) | 对账账单、账单行、确认收款等数据类型 |
| [features/finance/model/reconciliationSchemas.ts](src/features/finance/model/reconciliationSchemas.ts) | 对账确认、规范化账单导入的校验规则 |
| [features/finance/model/exportFinance.ts](src/features/finance/model/exportFinance.ts) | 财务流水和报表的浏览器 CSV 下载逻辑 |
| [features/finance/ui/FinanceWorkspace.tsx](src/features/finance/ui/FinanceWorkspace.tsx) | 财务/报表共用的查询、数据加载和视图组合工作区 |
| [features/finance/ui/BusinessOverview.tsx](src/features/finance/ui/BusinessOverview.tsx) | 在首页工作台展示授权范围内的经营指标 |
| [features/finance/ui/ReportPanels.tsx](src/features/finance/ui/ReportPanels.tsx) | 汇总、渠道、趋势等财务报表展示区 |
| [features/finance/ui/ReconciliationPanel.tsx](src/features/finance/ui/ReconciliationPanel.tsx) | 对账单导入、查询与收款确认交互 |
| [features/finance/ui/SettlementDialog.tsx](src/features/finance/ui/SettlementDialog.tsx) | 按门店/营业日预览并提交日结 |

#### `features/commission` 与 `features/dashboard`

| 文件 | 职责 |
| --- | --- |
| [features/commission/model/commissionTypes.ts](src/features/commission/model/commissionTypes.ts) | 绩效规则、绩效明细、报表等数据类型 |
| [features/commission/model/commissionSchemas.ts](src/features/commission/model/commissionSchemas.ts) | 绩效规则与结算表单校验 |
| [features/commission/ui/CommissionWorkspace.tsx](src/features/commission/ui/CommissionWorkspace.tsx) | 员工绩效规则、明细、确认、月结和 CSV 导出工作区 |
| [features/dashboard/ui/SalonDashboard.tsx](src/features/dashboard/ui/SalonDashboard.tsx) | 首页工作台，组合业务指标、最近订单、库存提醒等 |

### 7.5 公共请求、工具、Hooks 与配置（21 个文件）

| 文件 | 职责 |
| --- | --- |
| [shared/api/client.ts](src/shared/api/client.ts) | 唯一 Axios 实例、认证/租户请求头、响应解包、统一错误及请求计数回调 |
| [shared/api/modules/authApi.ts](src/shared/api/modules/authApi.ts) | 登录、当前用户、改密和当前用户数据归一化 |
| [shared/api/modules/systemApi.ts](src/shared/api/modules/systemApi.ts) | 用户、角色、菜单、部门、租户、门店、字典、文件等系统请求；也保留少量会员接口 |
| [shared/api/modules/memberApi.ts](src/shared/api/modules/memberApi.ts) | 会员、等级、标签、余额与积分相关请求 |
| [shared/api/modules/memberSettingsApi.ts](src/shared/api/modules/memberSettingsApi.ts) | 会员设置能力、详情、修改接口；目前也在此定义设置响应类型 |
| [shared/api/modules/serviceApi.ts](src/shared/api/modules/serviceApi.ts) | 服务分类与服务项目接口 |
| [shared/api/modules/goodsApi.ts](src/shared/api/modules/goodsApi.ts) | 商品分类与商品接口 |
| [shared/api/modules/orderApi.ts](src/shared/api/modules/orderApi.ts) | 订单查询、挂单、开单、支付、退款及人员相关接口 |
| [shared/api/modules/rechargeApi.ts](src/shared/api/modules/rechargeApi.ts) | 充值活动、充值订单、扫码支付和充值退款等接口 |
| [shared/api/modules/payConfigApi.ts](src/shared/api/modules/payConfigApi.ts) | 租户支付渠道配置、验参、选项等接口 |
| [shared/api/modules/financeApi.ts](src/shared/api/modules/financeApi.ts) | 财务报表、流水、导出数据、日结与门店选项等接口 |
| [shared/api/modules/reconciliationApi.ts](src/shared/api/modules/reconciliationApi.ts) | 对账单列表、详情、导入及确认接口 |
| [shared/api/modules/commissionApi.ts](src/shared/api/modules/commissionApi.ts) | 员工绩效规则、记录、报表及结算等接口 |
| [shared/config/env.ts](src/shared/config/env.ts) | 读取 `import.meta.env` 并提供默认值；开发代理本身由 Vite 配置读取环境变量 |
| [shared/hooks/useDebounce.ts](src/shared/hooks/useDebounce.ts) | 延迟输出输入值，常用于等待用户暂停打字后查询 |
| [shared/hooks/useDialog.ts](src/shared/hooks/useDialog.ts) | 弹窗/抽屉焦点、Tab 循环、Esc、滚动锁和多层弹窗顺序 |
| [shared/lib/authToken.ts](src/shared/lib/authToken.ts) | 不依赖 React/store 的 token 内存与本地存储读写 |
| [shared/lib/tenantScope.ts](src/shared/lib/tenantScope.ts) | 请求侧租户范围、切换版本与取消信号，不依赖 React/store |
| [shared/lib/cn.ts](src/shared/lib/cn.ts) | 封装 `clsx` 和 `tailwind-merge` 合并样式类 |
| [shared/lib/format.ts](src/shared/lib/format.ts) | 日期、数值、金额展示及部分后端值归一化 |
| [shared/lib/dict.ts](src/shared/lib/dict.ts) | 处理后端字典文本，未匹配时统一使用“暂无”等回退文案 |

### 7.6 公共界面组件（21 个文件）

| 文件 | 职责 |
| --- | --- |
| [shared/ui/Button.tsx](src/shared/ui/Button.tsx) | 按钮外观、尺寸、图标和加载状态 |
| [shared/ui/Input.tsx](src/shared/ui/Input.tsx) | 输入框、错误外观、一键清除及原生输入属性透传 |
| [shared/ui/Textarea.tsx](src/shared/ui/Textarea.tsx) | 多行文本输入 |
| [shared/ui/Select.tsx](src/shared/ui/Select.tsx) | 通用下拉选择 |
| [shared/ui/Field.tsx](src/shared/ui/Field.tsx) | 表单项标签、提示和就近错误消息 |
| [shared/ui/Badge.tsx](src/shared/ui/Badge.tsx) | 状态、类型等标签徽标 |
| [shared/ui/Card.tsx](src/shared/ui/Card.tsx) | 带标题/操作区的内容分区卡片 |
| [shared/ui/StatCard.tsx](src/shared/ui/StatCard.tsx) | 数字指标/资产卡片，提供标题、操作和次级信息 |
| [shared/ui/Table.tsx](src/shared/ui/Table.tsx) | 声明式表格列、行渲染、加载与空数据展示 |
| [shared/ui/Pagination.tsx](src/shared/ui/Pagination.tsx) | 受控分页交互 |
| [shared/ui/Modal.tsx](src/shared/ui/Modal.tsx) | 模态弹窗容器，复用 `useDialog` |
| [shared/ui/Drawer.tsx](src/shared/ui/Drawer.tsx) | 侧边抽屉容器，复用 `useDialog` |
| [shared/ui/ConfirmDialog.tsx](src/shared/ui/ConfirmDialog.tsx) | 删除、启停等操作的确认弹窗 |
| [shared/ui/Spinner.tsx](src/shared/ui/Spinner.tsx) | 小型加载指示器 |
| [shared/ui/PageLoading.tsx](src/shared/ui/PageLoading.tsx) | 页面/较大区域的等待状态 |
| [shared/ui/EmptyState.tsx](src/shared/ui/EmptyState.tsx) | 暂无数据/暂无记录等空状态 |
| [shared/ui/RequestError.tsx](src/shared/ui/RequestError.tsx) | 请求失败提示及重试入口，与空数据分开展示 |
| [shared/ui/QrCode.tsx](src/shared/ui/QrCode.tsx) | 用 `qrcode` 在本地生成并展示支付二维码 |
| [shared/ui/IconPicker.tsx](src/shared/ui/IconPicker.tsx) | 图标选择交互，供需要配置图标的表单使用 |
| [shared/ui/SalonArtwork.tsx](src/shared/ui/SalonArtwork.tsx) | 登录页美业品牌 SVG 插画与轻动画 |
| [shared/ui/CategoryPage.tsx](src/shared/ui/CategoryPage.tsx) | 服务分类/商品分类复用的完整管理界面，包含查询、表单和权限逻辑；比基础 UI 更有业务含义 |

### 7.7 全局状态与全局类型（5 个文件）

| 文件 | 职责 |
| --- | --- |
| [store/useAuthStore.ts](src/store/useAuthStore.ts) | 登录会话、当前用户、角色/权限判断及持久化 |
| [store/useAppStore.ts](src/store/useAppStore.ts) | 主题、全局请求计数，持久化主题 |
| [store/useTenantStore.ts](src/store/useTenantStore.ts) | 当前选中租户，联动请求范围 |
| [store/useMemberSettingsStore.ts](src/store/useMemberSettingsStore.ts) | 跨页面会员积分能力配置，隔离过期会话/租户的返回结果 |
| [types/index.ts](src/types/index.ts) | 通用 `ApiResponse`、`PageData`、分页参数和树形选项类型 |

### 7.8 图片与静态资源（`src` 内 4 个，另有 `public` 资源）

| 文件 | 含义 |
| --- | --- |
| [assets/react.svg](src/assets/react.svg) | React 标志资源，通常来自初始脚手架 |
| [assets/vite.svg](src/assets/vite.svg) | Vite 标志资源，通常来自初始脚手架 |
| [assets/hero.png](src/assets/hero.png) | 源码侧主视觉图片资源 |
| [assets/hair-salon-login-hero.png](src/assets/hair-salon-login-hero.png) | 登录主视觉图片资源 |
| [public/favicon.svg](public/favicon.svg) | 浏览器标签页图标，`index.html` 通过 `/favicon.svg` 引用 |
| [public/icons.svg](public/icons.svg) | 放在静态公共目录的 SVG 图标资源 |

当前登录布局直接使用 `SalonArtwork` SVG 组件。图片留在目录中不代表当前界面一定在使用它；若要清理资源，还应单独检查全仓引用、构建和页面效果。

## 8. 想改一个功能，该找哪里

| 想做的事 | 先看哪里 | 通常还要同步哪里 |
| --- | --- | --- |
| 了解某个网址显示什么 | `router/index.tsx` | 对应 `pages/*Page.tsx` |
| 改用户管理界面 | `features/system/ui/UserManagement.tsx` | 相关 schema、types、`systemApi.ts` |
| 改会员列表/档案 | `pages/MemberPage.tsx` | `features/member/model`、相关会员 UI、`memberApi.ts` |
| 改收银开单流程 | `features/order/ui/CashierWorkbench.tsx` | 相关弹窗、`orderTypes.ts`、`orderApi.ts` |
| 改订单本地预计算 | `orderPricing.ts` / `orderSettlement.ts` | `orderSchemas.ts`、已有测试，以及后端计算契约 |
| 增加一个表单字段 | 对应表单组件 | schema 校验、types、请求 payload、后端字段 |
| 改某个接口 URL/参数 | `shared/api/modules/*Api.ts` | 对应类型、调用方、后端契约 |
| 改所有请求公共行为 | `shared/api/client.ts` | 必要时 `AppProviders.tsx`、token/租户工具 |
| 改菜单显示或映射 | `app/layouts/MainLayout.tsx` | 路由表、后端菜单/权限数据 |
| 改页面访问权限 | 路由中的 `PermissionRoute` | 页面按钮权限和后端 `@PreAuthorize` |
| 改全站颜色/字体 | `src/index.css` | 特定组件中显式写入的样式 |
| 改所有按钮/输入框外观 | `shared/ui/Button.tsx` / `Input.tsx` | 受影响页面的实际效果 |
| 改开发时访问的后端 | `.env` 的代理目标、`vite.config.ts` | 后端实际端口 |
| 新增一个后台页面 | 页面、业务模块、API/types/schema | 路由、导航映射、后端菜单和权限 |

例如给会员新增“职业”字段，通常不只改一个 `.tsx`：先确认后端接口支持，再修改会员类型、表单校验、表单 UI、入参映射和详情展示。文件多是因为这些职责被拆开了。

## 9. 当前值得注意的结构差异

这些是本次阅读代码时确认的现状，不等于已经完成了一次全面质量审计。

1. **分层落实不一致。** 用户、角色等页面入口很薄，会员、商品、支付配置等页面仍集中较多业务；找代码时不能只盯着 `features`。
2. **部分文件偏大。** 核对时 `MemberPage.tsx` 为 1551 行，`CashierWorkbench.tsx` 为 923 行；后续修改相关功能时，可以按实际边界逐步拆分表单、详情、查询逻辑，不必先全项目重写。
3. **README 已滞后。** 其中仍将部门/字典/租户等列为待完善，也只列出早期页面，和当前代码不一致。
4. **“strict”尚未落地。** 文档规范写了 strict，但当前 TypeScript 配置没有开启；开启前应单独评估现有类型报错。
5. **开发代理默认端口不一致。** `.env.example` 为 `8080`，Vite 无配置回退为 `8081`。
6. **静态检查存在两套配置。** ESLint 和 Oxlint 都已安装，当前 `npm run lint` 只走 ESLint。
7. **已有测试但没有 npm 测试脚本。** 两个测试文件使用 Node 内置测试器，范围集中在订单相关逻辑，并未覆盖所有页面。
8. **部分公共层带有业务依赖。** 例如 `CategoryPage` 是完整分类管理界面，会引用业务类型和登录 store；不能把当前 `shared` 理解成完全与业务无关的基础库。

本次新增的是导读文档；业务代码、配置与既有工作区改动未作调整。

## 10. 建议从哪几个文件开始读

按以下顺序看，每一步只回答一个问题：

1. `package.json`：用了什么库，有哪些命令？
2. `main.tsx` → `App.tsx`：应用怎样启动？
3. `router/index.tsx`：网址怎样对应页面？
4. `pages/UserPage.tsx` → `features/system/ui/UserManagement.tsx`：页面入口与业务组件怎样配合？
5. `shared/api/modules/systemApi.ts` → `shared/api/client.ts`：业务请求怎样发给后端？
6. `features/system/model/systemTypes.ts` / `systemSchemas.ts`：字段定义和输入校验分别在哪？
7. `store/useAuthStore.ts` → `app/layouts/MainLayout.tsx`：登录、权限、菜单怎样影响界面？
8. 再对照 `pages/MemberPage.tsx` 和 `features/order/` 理解更复杂的业务。

常用命令在 `frontend/` 目录运行：

```powershell
npm run dev          # 开发服务
npm run build        # TypeScript 检查 + Vite 生产构建
npm run preview      # 本地预览构建产物
npm run lint         # ESLint 检查
npm run lint:fix     # ESLint 自动修复，会修改文件
npm run format       # Prettier 格式化，会修改文件

# 当前已有的订单逻辑测试（本次文档梳理未执行这些测试）
node --test tests/orderPricing.test.mjs tests/orderSettlement.test.mjs
```

先读通“一个网址 → 一个页面 → 一个 API → 返回数据更新界面”的链路，再深入某个业务，比从头逐个阅读所有文件更容易建立理解。
