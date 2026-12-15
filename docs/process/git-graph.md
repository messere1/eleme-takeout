# Git 提交历史图(gitGraph)

> 由 `scripts/gitgraph_to_mermaid.py` 从 `git log --all` 自动生成，覆盖 main 与全部 feature 分支。
> 分支名优先取真实 ref（如 `feature/lrd`），拓扑自动切分出的临时分支命名为 `feature-N`。

```mermaid
%%{init: { 'gitGraph': {'mainBranchName': 'main', 'showCommitLabel': true, 'rotateCommitLabel': false} } }%%
gitGraph
  commit id:"4120ae4 test(phase-1): establish backend red baseline"
  commit id:"3ee3378 test(phase-1): establish frontend entry baseline"
  commit id:"1149d8a docs(phase-1): document test-first delivery baseline"
  commit id:"d84bfc2 docs(api): define phase-one integration contract"
  commit id:"e339140 docs(phase-1): Revise test report structure and content"
  commit id:"d2598ae SRS commit"
  branch feature-1
  branch feature-2
  checkout feature-1
  commit id:"4f02820 userservice实现"
  branch feature-3
  checkout feature-2
  merge feature-1 id:"2735516 Merge pull request  1 from messere1/feature/lrd"
  checkout main
  commit id:"a06198f chore(frontend): add vitest test infrastructure (setup/mountView/session/api stubs)"
  checkout feature-3
  commit id:"96c8f16 实现了merchant，category，shop"
  checkout main
  commit id:"24987e7 test(FR-001): register page red baseline"
  checkout feature-3
  commit id:"2dfae53 remove unsed items"
  checkout main
  commit id:"19b527b test(FR-002): login page red baseline"
  checkout feature-2
  merge main id:"08c3fe6 Merge branch  main  of github.com:messere1/eleme-takeout"
  commit id:"0c52951 login regeister test"
  branch feature-4
  branch feature-5
  checkout feature-3
  merge feature-2 id:"f8a0f1f Merge remote-tracking branch  origin/main  into feature/lrd"
  branch feature-6
  checkout feature-5
  merge feature-3 id:"0b16177 Merge pull request  2 from messere1/feature/lrd"
  checkout feature-2
  commit id:"240781e 简单登录和注册页面（未适配后端代码）"
  checkout feature-6
  commit id:"e3182eb product finished"
  checkout feature-2
  commit id:"939a169 css update"
  checkout feature-6
  commit id:"628c847 auth,cart,order finished"
  checkout feature-5
  merge feature-2 id:"ad26374 Merge branch  main  of github.com:messere1/eleme-takeout"
  checkout feature-6
  merge feature-5 id:"4a07853 Merge pull request  3 from messere1/feature/lrd"
  commit id:"ec9a6e7 Cart_test  shop_test"
  commit id:"b2bbd85 Cart  Shop"
  commit id:"56c8992 Order_test  Order_Detail_test"
  commit id:"d9ad443 Order  Order_Detail"
  commit id:"d6281f5 usrpart test"
  commit id:"b9443c8 usrpart"
  commit id:"758ca58 Merchant test"
  commit id:"d134978 Merchant part"
  branch feature-7
  checkout feature-7
  commit id:"58fe602 css update    homepage update"
  checkout feature-6
  commit id:"42caa67 auth,cart,catalog,common test passed,auth,cart code modified"
  checkout feature-7
  commit id:"368f112 用户和商家登录和注册界面重构"
  commit id:"f483c02 merchant service front test"
  checkout feature-6
  merge feature-7 id:"e521f1e Merge remote-tracking branch  origin/main"
  commit id:"d1fc5f4 order code modified,test passed"
  commit id:"7455ae2 页面更改+srsupdate"
  commit id:"5176791 test(phase-1): cover missing boundary and authorization scenarios"
  commit id:"578902a docs(test): record phase-one gap review and frontend cases"
  commit id:"11d2c21 test(phase-1): cover frontend failure and closed-shop states"
  commit id:"234a083 test(frontend): isolate app mount from shop API"
  commit id:"5c5dfec docs(test): update phase-one regression evidence"
  commit id:"2cc64f6 test(frontend): stabilize app mount under full suite load"
  commit id:"684961a docs(test): refresh results after latest integration"
  commit id:"7c95430 docs(test): record final integrated regression status"
  commit id:"58797e1 Cart and Shop 前端修改"
  branch feature-8
  checkout feature-8
  commit id:"2489c9a test(phase-1): add SRS V1.2 P0 regression cases"
  checkout feature-6
  commit id:"b0619f6 cart,auth,order等前端修改根据SRS V1.2 P0"
  checkout feature-8
  merge feature-6 id:"0d8b0bd Merge remote-tracking branch  origin/main"
  branch feature-9
  checkout feature-9
  commit id:"90bbd53 implement shop and product APIs"
  checkout feature-8
  commit id:"eb405e6 front update"
  commit id:"26ab543 主页分页功能"
  branch feature-10
  checkout feature-9
  merge feature-8 id:"e379032 Merge remote-tracking branch  origin/main  into feature/lrd"
  commit id:"1e7e5cb chore: clean generated files and formatting"
  branch feature-11
  checkout feature-8
  merge feature-9 id:"ee408fa Merge pull request  4 from messere1/feature/lrd"
  checkout feature-11
  commit id:"8afae21 完成数据库docker配置"
  branch feature-12
  checkout feature-8
  commit id:"1a16150 前端代码功能补全"
  checkout feature-12
  commit id:"0860046 docker联调成功"
  checkout feature-8
  commit id:"4759a65 test(final): adapt order tests and record results"
  checkout feature-12
  commit id:"ef82a7d debug"
  checkout feature-8
  commit id:"2e31f12 test(coverage): cover order and product workflows"
  branch feature-13
  checkout feature-11
  merge feature-8 id:"25cdea2 Merge pull request  5 from messere1/feature/lrd"
  checkout feature-8
  commit id:"46a1675  订单页面，主页，用户页面，商家页面修改"
  checkout feature-11
  commit id:"eec4b0c 前端订单界面修bug"
  checkout feature-8
  merge feature-11 id:"338959d Merge branch  main  of github.com:messere1/eleme-takeout"
  branch feature-14
  checkout feature-14
  commit id:"19a0f17 Delete 83f3faa2d20ead7bf0046f6692da80d9.jpg"
  checkout feature-8
  commit id:"be7fead 自适应手机界面"
  checkout feature-14
  merge feature-8 id:"7f7c65c Merge branch  main  of github.com:messere1/eleme-takeout"
  commit id:"22cb716 srs update"
  commit id:"a4062a8 docs(srs): establish v1.4 requirements baseline"
  commit id:"df94ded test(srs-v1.4): add changed-requirement red tests"
  branch feature-15
  checkout feature-15
  commit id:"7c2a297 前端修改"
  checkout feature-14
  commit id:"8636f07 test(phase2): define complete changed-requirement red baseline"
  checkout feature-15
  commit id:"9d06ff8 页面滚动效果添加"
  checkout feature-14
  commit id:"699989c test(phase2): activate payment refund deletion and rider acceptance"
  checkout feature-15
  commit id:"78f078d 搜索页面增加"
  branch feature-16
  checkout feature-14
  commit id:"21196a4 test(frontend): stabilize full-suite mount verification"
  checkout feature-12
  merge feature-15 id:"d963422 Merge remote-tracking branch  origin/main  into feature/lrd"
  checkout feature-14
  commit id:"87891b8 test(frontend): extend mocks for phase2 workflows"
  commit id:"cce250a feat(phase2): complete platform roles payment delivery and media workflows"
  commit id:"f3468a7 docs(phase2): publish complete SRS API contract and test record"
  commit id:"f0248fa fix(cart): make delivery info persistence database portable"
  commit id:"dfafae7 docs(test): record database portability regression"
  commit id:"d1ce2ae docs(srs): fix external interface table layout"
  commit id:"870ddf1 test(frontend): define remote UI integration contract"
  checkout feature-15
  merge feature-14 id:"99e6671 Merge remote-tracking branch  origin/main"
  commit id:"7ea5368 test(database): require usable demo login data"
  commit id:"cd10712 chore(database): provide usable demo accounts"
  commit id:"62d5b1b docs(test): record remote integration and coverage"
  branch feature-17
  checkout feature-12
  merge feature-15 id:"1fb788b Merge remote-tracking branch  origin/main  into feature/lrd"
  checkout feature-15
  commit id:"661dd0b fix(dev): support legacy docker compose"
  commit id:"3a81517 docs(test): record PostgreSQL integration verification"
  branch feature-18
  checkout feature-18
  commit id:"6c6ae03 订单状态修改"
  checkout feature-15
  commit id:"0f9726e test(auth): cover four-role workspace isolation"
  checkout feature-18
  commit id:"9dcadd8 根据SRS V2.0需求更新测试代码"
  checkout feature-15
  commit id:"27a5503 docs(test): record four-role end-to-end verification"
  checkout feature-12
  merge feature-18 id:"26a02d4 Merge remote-tracking branch  origin/main  into feature/lrd"
  commit id:"ebd84d8 fix test code"
  commit id:"56dd9e5 auth,cart,order,refund modified"
  branch feature-19
  checkout feature-19
  commit id:"e2bf0c2 后端链路改造部分完成"
  checkout feature-12
  commit id:"ad2f12f front update"
  checkout feature-15
  merge feature-12 id:"3ee9e8b Merge remote-tracking branch  origin/main"
  checkout feature-19
  commit id:"69fe969 增加了店铺经营时间、按照品类筛选店铺"
  checkout feature-15
  commit id:"e47045c docs(test): record post-merge impact regression"
  commit id:"df2ad78 test(concurrency): add failing fifty-request race coverage"
  commit id:"be74651 test(config): support fifty-thread database contention"
  commit id:"d25c487 docs(test): record fifty-request concurrency evidence"
  branch feature-20
  checkout feature-20
  commit id:"9a0a3e6 test(docs): record mobile viewport regression finding"
  checkout feature-15
  commit id:"c0ee3db 修复了前端和后端的冲突，同时修复了前端商家端商品管理页面重新登陆后失效的问题"
  checkout feature-20
  commit id:"d585faa test(frontend): define mobile admin list card contract"
  commit id:"72f4ff4 fix(frontend): keep admin actions visible on mobile"
  commit id:"e593792 test(frontend): expose missing merchant shop lookup"
  commit id:"d03df24 fix(frontend): load merchant products from owned shop"
  commit id:"712b9f9 docs(test): record admin and merchant UI fixes"
  checkout feature-15
  merge feature-20 id:"4c30270 Merge remote-tracking branch  origin/main"
  commit id:"09849c4 admin,refund代码修改"
  commit id:"2e211bc update"
  commit id:"e468217 test(integration): add isolated API browser and load probes"
  commit id:"602f1ce docs(test): record integration results and open defects"
  commit id:"6fce7b7 test(upload): expose orphan file after partial write"
  commit id:"92275dd fix(upload): remove partial file when write fails"
  commit id:"c0ef76d fix(frontend): wrap order filters on narrow screens"
  commit id:"82a68d4 test(database): define old-volume upgrade acceptance"
  commit id:"d85bed1 fix(database): migrate existing PostgreSQL volumes safely"
  commit id:"e07df86 docs(test): record defect fixes and isolated retests"
  commit id:"a2113a0 修复了商铺和商品的图片上传和显示问题"
  commit id:"9c4db9f 前端新增骑手注册页面"
  commit id:"462ed9b 购物车页面横向溢出修改"
  branch feature-lrd
  checkout feature-19
  merge feature-15 id:"fcd4eaf 完成了骑手注册，品类筛选，营业时间完善"
  checkout feature-15
  merge feature-19 id:"ccb1008 Merge pull request  6 from messere1/feature/lrd"
  branch feature-21
  checkout feature-21
  commit id:"71653b4 前端商家时间显示及模糊搜索"
  checkout feature-15
  commit id:"a8e53a9 test: adapt upload write failure case to service refactor"
  checkout feature-21
  commit id:"61faf7d 前端商家时间显示及模糊搜索"
  checkout feature-15
  commit id:"c9f2a3f test: record isolated live interface and browser integration"
  checkout feature-21
  commit id:"0f9f7dc 类别列表变成可水平滚动的"
  commit id:"e249208 允许自建品类"
  checkout feature-15
  merge feature-21 id:"4fe4693 Merge remote-tracking branch  origin/main"
  commit id:"fd82f53 test: cover storefront navigation search uploads and hours"
  commit id:"8f09570 fix: keep latest storefront filter and search results"
  commit id:"bd81b4a test: verify storefront search across linked business categories"
  commit id:"0bf12fb test: verify live storefront search hours and image loading"
  commit id:"3ea60e9 test: verify shop search by product name"
  commit id:"a016d6a fix: search linked business categories and serve integration images"
  commit id:"9f55f49 docs: record storefront cases and isolated regression evidence"
  commit id:"1e306a3 test: require overnight business hours"
  commit id:"13e6f29 fix: support overnight shop hours and order boundaries"
  commit id:"9ae827c test: cover deletion refunds riders and overnight hours"
  commit id:"7699fdf test: require last-administrator protection"
  commit id:"931c19b fix: prevent disabling the last administrator"
  commit id:"7170566 test: run storefront checks in Edge and Chrome"
  commit id:"df4239c docs: record complete passing regression"
  branch feature-recommend-pipeline
  checkout feature-recommend-pipeline
  commit id:"6c8cde5 feat(recommend): 推荐模块重构为召回/打分/重排三段式"
  commit id:"3ed99c3 refactor(recommend): 与上游 overnight 改动对齐，消除重复实现"
  commit id:"2a2bf46 推荐卷轴滚动优化及商家图片显示"
  checkout feature-15
  merge feature-recommend-pipeline id:"d80af9a Merge pull request  7 from messere1/feature/recommend-pipeline"
  commit id:"7351d96 代码整理"
  commit id:"80f988f README更新"
  commit id:"a302e1a test: cover recommendation role and input boundaries"
  commit id:"5dba8a6 fix: isolate recommendation data by customer role"
  commit id:"9531d8b test: verify recommendation in isolated API and browsers"
  commit id:"5b86a71 docs: add recommendation regression evidence"
  commit id:"3145617 srs update"
  branch HEAD
  checkout HEAD
  commit id:"46e4e4d docs: add requirements and deployment guides"
  checkout feature-15
  commit id:"335d908 商家端商品品类添加冲突bug修改"
  checkout HEAD
  commit id:"fe6505a docs: rename requirements document"
  checkout feature-15
  commit id:"23c8f56 骑手订单数和商家营业额"
  checkout HEAD
  commit id:"c7b8484 docs: update requirements cover title"
  checkout feature-15
  commit id:"bfd42e6 商品详情页添加"
  checkout HEAD
  commit id:"f62e3b6 README update"
  checkout feature-15
  merge HEAD id:"fb016d8 Merge branch  main  of github.com:messere1/eleme-takeout"
```

## 统计

- 提交总数: **171**
- 合并提交: **24**
- mermaid 分支数: **25**（HEAD、feature-1、feature-10、feature-11、feature-12、feature-13、feature-14、feature-15、feature-16、feature-17、feature-18、feature-19、feature-2、feature-20、feature-21、feature-3、feature-4、feature-5、feature-6、feature-7、feature-8、feature-9、feature-lrd、feature-recommend-pipeline、main）
- 结构校验: **通过** —— 171 个提交、24 次合并,逐边一致
