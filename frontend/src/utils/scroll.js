// 横向滚动条的滚轮转发：鼠标纵向滚轮在未到两端时转为横向滚动，
// 到两端后把事件交回页面（Home 品类条/推荐卷轴共用）。
export function scrollHorizontallyOnWheel(event) {
  const el = event.currentTarget
  if (el.scrollWidth <= el.clientWidth) return
  const delta = event.deltaY
  const canRight = el.scrollLeft + el.clientWidth < el.scrollWidth - 1
  const canLeft = el.scrollLeft > 0
  if ((delta > 0 && !canRight) || (delta < 0 && !canLeft)) return
  el.scrollLeft += delta
  event.preventDefault()
  event.stopPropagation()
}
