// 通用展示格式化：全站统一口径，避免每个页面各写一份 fmt / fmtTime。

/** 金额展示：保留两位小数，空值按 0 处理。 */
export function formatMoney(value) {
  return (Number(value) || 0).toFixed(2)
}

/** 整数展示（积分、库存等）。 */
export function formatInteger(value) {
  return String(Number(value) || 0)
}

/** 日期时间展示：截到分钟，空值返回 fallback。 */
export function formatDateTime(value, fallback = '') {
  return value ? String(value).replace('T', ' ').slice(0, 16) : fallback
}

/** 营业时间展示：后端返回 "HH:mm" 或 "HH:mm:ss"，只取前五位。 */
export function formatClock(value) {
  return value ? String(value).slice(0, 5) : ''
}

function pad2(value) {
  return String(value).padStart(2, '0')
}

/** 秒数格式化为 mm:ss。 */
export function formatDuration(totalSeconds) {
  const seconds = Math.max(0, Math.floor(Number(totalSeconds) || 0))
  return `${pad2(Math.floor(seconds / 60))}:${pad2(seconds % 60)}`
}

/** 手机号脱敏：保留前三后四。 */
export function maskPhone(phone, emptyText = '未绑定手机号') {
  const text = String(phone || '')
  if (text.length < 7) return text || emptyText
  return `${text.slice(0, 3)}****${text.slice(-4)}`
}

/** 四舍五入到指定小数位（避免页面里散落 toFixed 魔法数）。 */
export function toFixedNumber(value, digits = 2) {
  return (Number(value) || 0).toFixed(digits)
}
