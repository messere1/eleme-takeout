<script setup>
// 首页热搜条 + 三图轮播主视觉活动区 + 快捷入口瓷片。
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { HOT_KEYWORDS, PROMO_TILES } from '@/domain/storefront'
import { foodPhoto } from '@/utils/foodPhotos'

const emit = defineEmits(['search', 'open-tile'])

const SLIDES = [
  {
    photo: foodPhoto('cantonese-roast'),
    eyebrow: '校园严选 · 午间必吃',
    title: '明炉烧腊与热炒现做，准时热送',
    desc: '18 家精选合作门店满减叠加，支持虚拟钱包免息授信与积分抵现',
    perks: ['平均22分钟达', '满减叠积分', '高德实时追踪'],
    query: '烧腊',
  },
  {
    photo: foodPhoto('specialty-coffee'),
    eyebrow: '精品下午茶 · 免配送费',
    title: '现磨生椰拿铁 × 法式现烤可颂',
    desc: 'SOE 精品豆与动物奶油烘焙，积分商城同步上线 26 款爆款直兑',
    perks: ['免配送费', '现磨现烤', '260积分起兑'],
    query: '拿铁',
  },
  {
    photo: foodPhoto('spicy-crayfish'),
    eyebrow: '深夜食堂 · 宿舍聚餐',
    title: '十三香小龙虾与果木炭烤热乎到寝',
    desc: '保温锡纸现烧现送，骑手位置全链路实景可视，满 88 立减 18',
    perks: ['满88减18', '保温直送', '夜宵专送'],
    query: '龙虾',
  },
]

const current = ref(0)
let timer = null

function goSlide(idx) {
  current.value = (idx + SLIDES.length) % SLIDES.length
}

function startAuto() {
  if (typeof navigator !== 'undefined' && /jsdom/i.test(navigator.userAgent || '')) return
  stopAuto()
  timer = setInterval(() => {
    goSlide(current.value + 1)
  }, 5500)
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
      @mouseenter="stopAuto"
      @mouseleave="startAuto"
      @click="emit('search', SLIDES[current].query)"
    >
      <img
        class="hero-photo"
        :src="SLIDES[current].photo"
        :alt="SLIDES[current].title"
        fetchpriority="high"
      />
      <div class="hero-brand">
        <span class="hero-eyebrow">{{ SLIDES[current].eyebrow }}</span>
        <h2>{{ SLIDES[current].title }}</h2>
        <p>{{ SLIDES[current].desc }}</p>
        <div class="hero-perks">
          <span v-for="perk in SLIDES[current].perks" :key="perk">{{ perk }}</span>
        </div>
      </div>

      <div class="hero-controls" @click.stop>
        <div class="hero-dots" role="tablist" aria-label="轮播切换">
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
        <div class="hero-arrows">
          <button type="button" class="arrow-btn" aria-label="上一张" @click="goSlide(current - 1)">‹</button>
          <button type="button" class="arrow-btn" aria-label="下一张" @click="goSlide(current + 1)">›</button>
        </div>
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
  grid-template-columns: minmax(0, 1.42fr) minmax(0, 1fr);
  gap: 0.8rem;
  flex: 0 0 auto;
}
.flash-hero {
  position: relative;
  isolation: isolate;
  display: flex;
  align-items: flex-end;
  min-height: 13.4rem;
  overflow: hidden;
  border-radius: 20px;
  background: #231108;
  color: #fff;
  cursor: pointer;
  box-shadow: 0 10px 28px rgba(35, 17, 8, 0.14);
}
.hero-photo {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  z-index: -2;
  transition: transform 0.55s ease;
}
.flash-hero:hover .hero-photo {
  transform: scale(1.045);
}
.flash-hero::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background: linear-gradient(100deg, rgba(20, 9, 4, 0.92) 0%, rgba(28, 12, 5, 0.68) 54%, rgba(28, 12, 5, 0.14) 100%);
}
.hero-brand {
  padding: 1.4rem 1.55rem 2.3rem;
  display: flex;
  flex-direction: column;
  gap: 0.48rem;
  max-width: 86%;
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
  font-size: clamp(1.38rem, 2.7vw, 1.92rem);
  line-height: 1.2;
  margin: 0;
  color: #ffffff;
  letter-spacing: -0.025em;
  text-shadow: 0 2px 10px rgba(0, 0, 0, 0.25);
}
.hero-brand p {
  margin: 0;
  font-size: 0.84rem;
  color: rgba(255, 246, 236, 0.92);
  line-height: 1.45;
}
.hero-perks {
  display: flex;
  flex-wrap: wrap;
  gap: 0.42rem;
  margin-top: 0.18rem;
}
.hero-perks span {
  font-size: 0.72rem;
  font-weight: 600;
  padding: 0.2rem 0.6rem;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.18);
  border: 1px solid rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(6px);
}
.hero-controls {
  position: absolute;
  left: 1.55rem;
  right: 1.15rem;
  bottom: 0.82rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.hero-dots {
  display: flex;
  align-items: center;
  gap: 0.36rem;
}
.hero-dot {
  width: 0.45rem;
  height: 0.45rem;
  border-radius: 999px;
  border: 0;
  padding: 0;
  background: rgba(255, 255, 255, 0.42);
  cursor: pointer;
  transition: all 0.2s ease;
}
.hero-dot.active {
  width: 1.45rem;
  background: #ffd100;
}
.hero-arrows {
  display: flex;
  gap: 0.35rem;
}
.arrow-btn {
  width: 1.75rem;
  height: 1.75rem;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.25);
  background: rgba(15, 23, 42, 0.45);
  color: #ffffff;
  font-size: 1rem;
  line-height: 1;
  cursor: pointer;
  display: grid;
  place-items: center;
  backdrop-filter: blur(4px);
}
.arrow-btn:hover {
  background: rgba(255, 85, 0, 0.85);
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
  .flash-hero {
    min-height: 11.2rem;
  }
}
@media (max-width: 640px) {
  .flash-hero {
    min-height: 10.2rem;
    border-radius: 16px;
  }
  .hero-brand {
    padding: 1rem 1.05rem 2.05rem;
    max-width: 96%;
  }
  .hero-controls {
    left: 1.05rem;
    right: 0.85rem;
    bottom: 0.65rem;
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
