// 首页滚动接管 composable：品牌栏/列表高度测量、滚轮与触摸滚动在列表与整页间转发。
// 只负责 DOM 滚动交互，不关心店铺数据。
import { computed, onMounted, onUnmounted, ref } from 'vue'

export function useScrollRelay({ currentPage, totalPages, loadMore }) {
  const brandHeight = ref(56) // 动态测量品牌栏高度
  const browseHeight = ref(0) // 店铺区可视高度：视口扣掉顶栏、吸顶搜索框和底栏
  const searchBox = ref(null)
  const browseBlock = ref(null)

  // 店铺区高度按真实测量值算，不再写死 rem：写死会在字号/缩放/安全区变化时
  // 比可用空间高出一截，底部被固定 Tab 挡住，最后一张卡片滚不出来。
  function measureShell() {
    const bar = document.querySelector('.brand-bar')
    if (bar) brandHeight.value = bar.offsetHeight
    const tabbar = document.querySelector('.tabbar')
    const searchHeight = searchBox.value ? searchBox.value.offsetHeight : 0
    const reserved =
      brandHeight.value + searchHeight + (tabbar ? tabbar.offsetHeight : 0) + 12
    browseHeight.value = Math.max(240, window.innerHeight - reserved)
  }

  const shellStyle = computed(() => ({
    '--brand-h': `${brandHeight.value}px`,
    ...(browseHeight.value ? { '--browse-h': `${browseHeight.value}px` } : {}),
  }))

  function maybeLoadMore() {
    const block = browseBlock.value
    if (!block) return
    const isScrollableInner = block.scrollHeight > block.clientHeight + 4 && getComputedStyle(block).overflowY !== 'visible'
    const nearBottom = isScrollableInner
      ? block.scrollTop + block.clientHeight >= block.scrollHeight - 60
      : window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 120
    if (nearBottom && currentPage.value < totalPages.value) {
      loadMore(currentPage.value + 1)
    }
  }

  function searchStuck() {
    const box = searchBox.value
    if (!box) return false
    return box.getBoundingClientRect().top <= brandHeight.value + 2
  }

  function relayScroll(delta) {
    const block = browseBlock.value
    if (!block || delta === 0) return false
    if (!searchStuck()) return false

    const canDown = block.scrollTop + block.clientHeight < block.scrollHeight - 1
    const canUp = block.scrollTop > 0

    if (delta > 0) {
      if (!canDown) return false
      block.scrollTop += delta
      maybeLoadMore()
    } else {
      if (!canUp) return false
      block.scrollTop += delta
    }
    return true
  }

  function onWindowWheel(event) {
    if (relayScroll(event.deltaY)) event.preventDefault()
  }

  let touchLastX = 0
  let touchLastY = 0

  function onWindowTouchStart(event) {
    touchLastX = event.touches[0]?.clientX ?? 0
    touchLastY = event.touches[0]?.clientY ?? 0
  }

  function onWindowTouchMove(event) {
    const point = event.touches[0]
    if (!point) return

    const dx = touchLastX - point.clientX
    const dy = touchLastY - point.clientY
    touchLastX = point.clientX
    touchLastY = point.clientY

    if (Math.abs(dx) > Math.abs(dy)) return

    if (relayScroll(dy)) event.preventDefault()
  }

  onMounted(() => {
    measureShell()
    window.addEventListener('wheel', onWindowWheel, { passive: false })
    window.addEventListener('touchstart', onWindowTouchStart, { passive: true })
    window.addEventListener('touchmove', onWindowTouchMove, { passive: false })
    window.addEventListener('scroll', maybeLoadMore, { passive: true })
    window.addEventListener('resize', measureShell)
  })

  onUnmounted(() => {
    window.removeEventListener('wheel', onWindowWheel)
    window.removeEventListener('touchstart', onWindowTouchStart)
    window.removeEventListener('touchmove', onWindowTouchMove)
    window.removeEventListener('scroll', maybeLoadMore)
    window.removeEventListener('resize', measureShell)
  })

  return {
    brandHeight,
    browseHeight,
    searchBox,
    browseBlock,
    shellStyle,
    measureShell,
    relayScroll,
    onWindowWheel,
    maybeLoadMore,
  }
}
