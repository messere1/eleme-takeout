<script setup>
// 首页热搜条 + 横向平滑轮播图 + 右侧快捷营销瓷片。
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { HOT_KEYWORDS, PROMO_TILES } from '@/domain/storefront'
import { foodPhoto } from '@/utils/foodPhotos'

const emit = defineEmits(['search', 'open-tile'])

const SLIDES = [
  {
    photo: foodPhoto('cantonese-roast'),
    eyebrow: '校园严选 · 午间必吃',
    title: '明炉烧腊与热炒现做，准时热送',
    desc: '金记港式茶餐厅现烤蜜汁叉烧配丝袜奶茶，满38减7，支持积分抵现',
    perks: ['平均24分钟达', '满38减7', '高德实时追踪'],
    cta: '进店点餐',
    to: '/shops/2013',
  },
  {
    photo: foodPhoto('specialty-coffee'),
    eyebrow: '精品下午茶 · 免配送费',
    title: '现磨生椰拿铁 × 法式现烤可颂',
    desc: '暮光手冲 SOE 现磨咖啡与焦糖巴斯克，积分商城 260 积分起直兑',
    perks: ['免配送费', '16分钟极速达', '积分可兑'],
    cta: '去逛咖啡馆',
    to: '/shops/2016',
  },
  {
    photo: foodPhoto('shaanxi-noodles'),
    eyebrow: '人气爆单 · 手工现扯',
    title: '秦川三合一油泼面 × 酥皮肉夹馍',
    desc: '现拉宽面泼秦椒热油，配千层酥皮腊汁肉夹馍，满25减5免配送费',
    perks: ['免配送费', '满25减5', '热乎到寝'],
    cta: '立即尝鲜',
    to: '/shops/2014',
  },
  {
    photo: foodPhoto('spicy-crayfish'),
    eyebrow: '深夜食堂 · 宿舍聚餐',
    title: '十三香小龙虾与果木炭烤热送',
    desc: '潜江鲜活青壳虾现刷现烧，保温直达，骑手实景位置全程可视',
    perks: ['满88减18', '保温直送', '夜宵专送'],
    cta: '夜宵下单',
    to: '/shops/2018',
  },
]

const current = ref(0)
const paused = ref(false)
let timer = null
let touchStartX = 0

function goSlide(idx) {
  current.value = (idx + SLIDES.length) % SLIDES.length
}

function openSlide(slide) {
  emit('open-tile', { to: slide.to })
}

function onTouchStart(e) {
  touchStartX = e.touches?.[0]?.clientX || 0
  paused.value = true
}

function onTouchEnd(e) {
  const endX = e.changedTouches?.[0]?.clientX || 0
  const dx = endX - touchStartX
  if (Math.abs(dx) > 40) {
    goSlide(dx < 0 ? current.value + 1 : current.value - 1)
  }
  paused.value = false
}

function startAuto() {
  if (typeof navigator !== 'undefined' && /jsdom/i.test(navigator.userAgent || '')) return
  stopAuto()
  timer = setInterval(() => {
    if (!paused.value) {
      goSlide(current.value + 1)
    }
  }, 4500)
}

function stopAuto() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

onMounted(startAuto)
onBeforeUnmount(stopAuto)
</script>

<template>
  <div class="hot-strip" aria-label="热门搜索">
    <span class="hot-label">
      <svg width="11" height="11" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M13.5 2s.5 3.5-2 6c-1.8 1.8-4.5 2.5-4.5 6a6 6 0 1 0 12 0c0-4.2-2.7-7.8-5.5-12Z"/></svg>
      热搜
    </span>
    <button
      v-for="word in HOT_KEYWORDS"
      :key="word"
      type="button"
      class="hot-pill"
      @click="emit('search', word)"
    >{{ word }}</button>
  </div>

  <section class="hero-stage">
    <div
      class="flash-hero"
      data-testid="home-hero-carousel"
      @mouseenter="paused = true"
      @mouseleave="paused = false"
      @touchstart.passive="onTouchStart"
      @touchend.passive="onTouchEnd"
    >
      <div
        class="carousel-track"
        :style="{ transform: `translateX(-${current * 100}%)` }"
      >
        <article
          v-for="slide in SLIDES"
          :key="slide.title"
          class="carousel-slide"
          @click="openSlide(slide)"
        >
          <img
            class="hero-photo"
            :src="slide.photo"
            :alt="slide.title"
            fetchpriority="high"
          />
          <div class="hero-scrim" aria-hidden="true"></div>
          <div class="hero-brand">
            <span class="hero-eyebrow">{{ slide.eyebrow }}</span>
            <h2>{{ slide.title }}</h2>
            <p>{{ slide.desc }}</p>
            <div class="hero-foot-row">
              <div class="hero-perks">
                <span v-for="perk in slide.perks" :key="perk">{{ perk }}</span>
              </div>
              <span class="hero-cta">{{ slide.cta }} →</span>
            </div>
          </div>
        </article>
      </div>

      <span class="slide-counter num">{{ current + 1 }} / {{ SLIDES.length }}</span>

      <button
        type="button"
        class="side-arrow left"
        aria-label="上一张"
        @click.stop="goSlide(current - 1)"
      >‹</button>
      <button
        type="button"
        class="side-arrow right"
        aria-label="下一张"
        @click.stop="goSlide(current + 1)"
      >›</button>

      <div class="hero-dots" role="tablist" aria-label="轮播切换" @click.stop>
        <button
          v-for="(slide, idx) in SLIDES"
          :key="slide.eyebrow"
          type="button"
          class="hero-dot"
          :class="{ active: idx === current }"
          :aria-label="`切换到第 ${idx + 1} 帧`"
          @click="goSlide(idx)"
        ></button>
      </div>
    </div>

    <div class="promo-tiles">
      <button
        v-for="tile in PROMO_TILES"
        :key="tile.title"
        type="button"
        class="promo-tile"
        :class="`tone-${tile.tone}`"
        @click="emit('open-tile', tile)"
      >
        <div class="tile-top">
          <span class="tile-ico" aria-hidden="true">
            <svg v-if="tile.icon === 'coupon'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2M13 17v2M13 11v2"/></svg>
            <svg v-else-if="tile.icon === 'points'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>
            <svg v-else-if="tile.icon === 'wallet'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1"/><path d="M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4"/></svg>
            <svg v-else width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/></svg>
          </span>
          <span class="tile-badge">{{ tile.badge }}</span>
        </div>
        <div class="tile-copy">
          <strong>{{ tile.title }}</strong>
          <small>{{ tile.sub }}</small>
        </div>
        <span class="tile-arrow" aria-hidden="true">→</span>
      </button>
    </div>
  </section>
</template>

<style scoped>
.hot-strip {
  display: flex;
  align-items: center;
  gap: 0.42rem;
  flex-wrap: nowrap;
  overflow-x: auto;
  max-width: 100%;
  min-width: 0;
  scrollbar-width: none;
  flex: 0 0 auto;
  padding: 0.12rem 0;
}
.hot-strip::-webkit-scrollbar { display: none; }
.hot-label {
  display: inline-flex;
  align-items: center;
  gap: 0.22rem;
  font-size: 0.74rem;
  font-weight: 700;
  color: #ff4500;
  background: #fff0e6;
  border-radius: 999px;
  padding: 0.2rem 0.6rem;
  flex-shrink: 0;
}
.hot-pill {
  border: 1px solid rgba(15, 23, 42, 0.06);
  background: #ffffff;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.24rem 0.76rem;
  font-size: 0.78rem;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  transition: all 0.16s ease;
}
.hot-pill:hover {
  border-color: #ffb88c;
  color: #ff4500;
  background: #fff7f0;
  transform: translateY(-1px);
}
.hero-stage {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(0, 1fr);
  gap: 0.8rem;
  flex: 0 0 auto;
}
.flash-hero {
  position: relative;
  min-height: 14.2rem;
  overflow: hidden;
  border-radius: 20px;
  background: #231108;
  color: #fff;
  box-shadow: 0 10px 28px rgba(35, 17, 8, 0.15);
}
.carousel-track {
  display: flex;
  width: 100%;
  height: 100%;
  min-height: 14.2rem;
  transition: transform 0.55s cubic-bezier(0.22, 1, 0.36, 1);
  will-change: transform;
}
.carousel-slide {
  position: relative;
  flex: 0 0 100%;
  width: 100%;
  min-height: 14.2rem;
  display: flex;
  align-items: flex-end;
  cursor: pointer;
  overflow: hidden;
}
.hero-photo {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  transition: transform 0.6s ease;
}
.carousel-slide:hover .hero-photo {
  transform: scale(1.045);
}
.hero-scrim {
  position: absolute;
  inset: 0;
  background: linear-gradient(100deg, rgba(18, 8, 3, 0.92) 0%, rgba(28, 12, 5, 0.66) 55%, rgba(28, 12, 5, 0.15) 100%);
  pointer-events: none;
}
.hero-brand {
  position: relative;
  z-index: 2;
  padding: 1.45rem 3.1rem 2.35rem 1.75rem;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
  width: 100%;
}
.hero-eyebrow {
  display: inline-flex;
  align-self: flex-start;
  background: linear-gradient(135deg, #ffe047 0%, #ffc000 100%);
  color: #2b1700;
  font-size: 0.72rem;
  font-weight: 800;
  padding: 0.2rem 0.68rem;
  border-radius: 999px;
  box-shadow: 0 2px 8px rgba(255, 200, 0, 0.3);
}
.hero-brand h2 {
  font-size: clamp(1.36rem, 2.6vw, 1.88rem);
  line-height: 1.22;
  margin: 0;
  color: #ffffff;
  letter-spacing: -0.02em;
  text-shadow: 0 2px 10px rgba(0, 0, 0, 0.28);
}
.hero-brand p {
  margin: 0;
  font-size: 0.84rem;
  color: rgba(255, 246, 236, 0.92);
  line-height: 1.45;
  max-width: 34rem;
}
.hero-foot-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
  margin-top: 0.2rem;
}
.hero-perks {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
}
.hero-perks span {
  font-size: 0.72rem;
  font-weight: 600;
  padding: 0.2rem 0.58rem;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.18);
  border: 1px solid rgba(255, 255, 255, 0.18);
  backdrop-filter: blur(6px);
}
.hero-cta {
  display: inline-flex;
  align-items: center;
  padding: 0.3rem 0.82rem;
  border-radius: 999px;
  background: #ffffff;
  color: #e64500;
  font-size: 0.78rem;
  font-weight: 700;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.22);
  transition: transform 0.16s ease, background 0.16s ease, color 0.16s ease;
}
.carousel-slide:hover .hero-cta {
  background: #ffd100;
  color: #2b1700;
  transform: translateX(2px);
}
.slide-counter {
  position: absolute;
  top: 0.85rem;
  right: 0.95rem;
  z-index: 3;
  font-size: 0.72rem;
  font-weight: 700;
  color: rgba(255, 255, 255, 0.92);
  background: rgba(15, 23, 42, 0.52);
  padding: 0.18rem 0.58rem;
  border-radius: 999px;
  backdrop-filter: blur(4px);
}
.side-arrow {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  z-index: 3;
  width: 2rem;
  height: 2rem;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.28);
  background: rgba(15, 23, 42, 0.42);
  color: #ffffff;
  font-size: 1.25rem;
  line-height: 1;
  display: grid;
  place-items: center;
  cursor: pointer;
  backdrop-filter: blur(4px);
  opacity: 0.82;
  transition: opacity 0.15s ease, background 0.15s ease, transform 0.15s ease;
}
.side-arrow.left { left: 0.65rem; }
.side-arrow.right { right: 0.65rem; }
.side-arrow:hover {
  opacity: 1;
  background: rgba(255, 85, 0, 0.9);
  transform: translateY(-50%) scale(1.06);
}
.hero-dots {
  position: absolute;
  left: 50%;
  bottom: 0.78rem;
  transform: translateX(-50%);
  z-index: 3;
  display: flex;
  align-items: center;
  gap: 0.4rem;
  padding: 0.22rem 0.5rem;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.36);
  backdrop-filter: blur(4px);
}
.hero-dot {
  width: 0.46rem;
  height: 0.46rem;
  border-radius: 999px;
  border: 0;
  padding: 0;
  background: rgba(255, 255, 255, 0.48);
  cursor: pointer;
  transition: all 0.22s ease;
}
.hero-dot.active {
  width: 1.55rem;
  background: #ffd100;
}

.promo-tiles {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.65rem;
}
.promo-tile {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.9rem 0.95rem;
  border-radius: 16px;
  border: 1px solid var(--border-soft);
  text-align: left;
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}
.promo-tile:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.08);
}
.tile-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.4rem;
}
.tile-ico {
  width: 2.1rem;
  height: 2.1rem;
  border-radius: 11px;
  display: grid;
  place-items: center;
}
.tile-badge {
  font-size: 0.68rem;
  font-weight: 700;
  padding: 0.14rem 0.5rem;
  border-radius: 999px;
}
.tile-copy {
  display: flex;
  flex-direction: column;
  gap: 0.18rem;
}
.tile-copy strong {
  font-size: 0.98rem;
  font-weight: 700;
  color: var(--text-primary);
}
.tile-copy small {
  font-size: 0.74rem;
  color: var(--text-secondary);
  line-height: 1.35;
}
.tile-arrow {
  position: absolute;
  right: 0.85rem;
  bottom: 0.78rem;
  font-size: 0.9rem;
  font-weight: 700;
  opacity: 0.55;
  transition: transform 0.16s ease, opacity 0.16s ease;
}
.promo-tile:hover .tile-arrow {
  transform: translateX(3px);
  opacity: 1;
}

.promo-tile.tone-orange {
  background: linear-gradient(145deg, #fff7f2 0%, #ffece1 100%);
  border-color: rgba(255, 85, 0, 0.14);
}
.tone-orange .tile-ico { background: rgba(255, 85, 0, 0.13); color: #ea4b00; }
.tone-orange .tile-badge { background: #ff5500; color: #fff; }
.tone-orange .tile-arrow { color: #ea4b00; }

.promo-tile.tone-gold {
  background: linear-gradient(145deg, #fffdf0 0%, #fff3c7 100%);
  border-color: rgba(217, 119, 6, 0.16);
}
.tone-gold .tile-ico { background: rgba(217, 119, 6, 0.14); color: #b45309; }
.tone-gold .tile-badge { background: #f59e0b; color: #fff; }
.tone-gold .tile-arrow { color: #b45309; }

.promo-tile.tone-blue {
  background: linear-gradient(145deg, #f3f8ff 0%, #e1eeff 100%);
  border-color: rgba(37, 99, 235, 0.14);
}
.tone-blue .tile-ico { background: rgba(37, 99, 235, 0.13); color: #1d4ed8; }
.tone-blue .tile-badge { background: #2563eb; color: #fff; }
.tone-blue .tile-arrow { color: #1d4ed8; }

.promo-tile.tone-purple {
  background: linear-gradient(145deg, #faf5ff 0%, #efe3ff 100%);
  border-color: rgba(124, 58, 237, 0.14);
}
.tone-purple .tile-ico { background: rgba(124, 58, 237, 0.13); color: #6d28d9; }
.tone-purple .tile-badge { background: #7c3aed; color: #fff; }
.tone-purple .tile-arrow { color: #6d28d9; }

@media (max-width: 900px) {
  .hero-stage {
    grid-template-columns: minmax(0, 1fr);
  }
  .flash-hero,
  .carousel-track,
  .carousel-slide {
    min-height: 12rem;
  }
}
@media (max-width: 640px) {
  .flash-hero,
  .carousel-track,
  .carousel-slide {
    min-height: 10.8rem;
    border-radius: 16px;
  }
  .hero-brand {
    padding: 1rem 2.4rem 2.15rem 1.05rem;
  }
  .side-arrow {
    width: 1.7rem;
    height: 1.7rem;
    font-size: 1rem;
  }
  .promo-tiles {
    gap: 0.5rem;
  }
  .promo-tile {
    padding: 0.72rem 0.78rem;
    border-radius: 13px;
  }
  .tile-ico {
    width: 1.8rem;
    height: 1.8rem;
  }
}
</style>
