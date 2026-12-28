# AGENTS.md

本文件记录在 SubPulse 仓库中协作开发时必须遵守的工程约定。

## Git 提交规范

- **高频、小步、按功能提交**：每完成一个独立的功能点、UI/排版优化或 Bug 修复，在相关检查与测试通过后，**立即执行一次本地 `git commit`**，不要把多个不相关的改动攒成一个大提交，方便用户逐条 Review。
- **提交信息格式**：遵循仓库现有的 Conventional Commits 风格，例如：
  - `feat(telegram): ...`
  - `fix(web): ...`
  - `refactor(worker): ...`
  - `docs: ...`
- **精准暂存**：只暂存当前任务实际修改的文件，不要顺手提交无关的本地未跟踪文件（如 `HANDOFF.md`、`local/` 等）。
- **推送策略**：默认只做本地提交；仅在用户明确要求时执行 `git push`。

## 变更前后的基础检查

提交前按改动范围执行对应检查，确保无回归：

- **文案与多语言**：新增或修改 `shared/locales/{zh-CN,en}/*.json` 后运行 `npm run i18n && npm run i18n:check`；UI 文案模板避免引入中点分隔符 `·`。
- **格式与静态检查**：`npm run format:check`、`npm run typecheck`、`npm run lint`。
- **测试与构建**：`npm test`（或先跑相关单测，最后回归全套）、涉及前端或 Worker 改动时验证 `npm run build`。
