// 页面通用的错误判定与兜底文案，避免各页面重复写 AUTH_INVALID/AUTH_EXPIRED 判断。

/** 登录态失效类错误：需要清理登录态并跳登录页。 */
export function isAuthError(error) {
  return error?.code === 'AUTH_INVALID' || error?.code === 'AUTH_EXPIRED'
}

/** 优先取后端/客户端给出的可读错误信息，否则用兜底文案。 */
export function errorMessage(error, fallback) {
  return error?.message || fallback
}
