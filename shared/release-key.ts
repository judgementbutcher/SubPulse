/**
 * SubPulse 发布清单的 Ed25519 公钥（SPKI PEM）。
 * 已移除上游 Calends 的公钥，避免接受第三方签名的清单。
 * 维护者若要启用 Docker 容器应用内一键更新，请运行 `node scripts/release-manifest.mjs keygen`：
 * - 私钥写入 GitHub Actions Secret `RELEASE_SIGNING_KEY`
 * - 公钥填到此处并随版本发布，更新器以此校验 release-manifest.json.sig
 *
 * 为空时更新器默认拒绝安装未签名清单（fail-closed），避免静默降级为无验签。
 */
export const RELEASE_PUBLIC_KEY_PEM = '';
