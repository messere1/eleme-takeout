<script setup>
// 首页热搜条 + 主视觉活动区 + 快捷入口瓷片。
import { HOT_KEYWORDS, PROMO_TILES } from '@/domain/storefront'
import { foodPhoto } from '@/utils/foodPhotos'

const emit = defineEmits(['search', 'open-tile'])
</script>

<template>
  <div class="hot-strip" aria-label="热门搜索">
    <span class="hot-label">热搜</span>
    <button
      v-for="word in HOT_KEYWORDS"
      :key="word"
      type="button"
      class="hot-pill"
      @click="emit('search', word)"
    >{{ word }}</button>
  </div>

  <section class="hero-stage">
    <div class="flash-hero" @click="emit('search', '香锅')">
      <img class="hero-photo" :src="foodPhoto('spicy-hotpot')" alt="" fetchpriority="high" />
      <div class="hero-brand">
        <span class="hero-eyebrow">午间特惠</span>
        <h2>热食现做，准时送达</h2>
        <p>周边多家合作门店满减叠加，支持红包与积分抵扣</p>
        <div class="hero-perks">
          <span>准时送达</span>
          <span>满减优惠</span>
          <span>积分抵现</span>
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
        <div class="tile-copy">
          <span class="tile-badge">{{ tile.badge }}</span>
          <strong>{{ tile.title }}</strong>
          <small>{{ tile.sub }}</small>
        </div>
        <span class="tile-arrow" aria-hidden="true">›</span>
      </button>
    </div>
  </section>
</template>

<style scoped>
.hot-strip {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: nowrap;
  overflow-x: auto;
  max-width: 100%;
  min-width: 0;
  scrollbar-width: none;
  flex: 0 0 auto;
  padding: 0.1rem 0;
}
.hot-strip::-webkit-scrollbar { display: none; }
.hot-label {
  font-size: 0.74rem;
  font-weight: 700;
  color: #ff4500;
  background: #fff0e6;
  border-radius: 999px;
  padding: 0.18rem 0.55rem;
  flex-shrink: 0;
}
.hot-pill {
  border: 1px solid rgba(15, 23, 42, 0.06);
  background: #ffffff;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.22rem 0.7rem;
  font-size: 0.78rem;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  transition: all 0.15s ease;
}
.hot-pill:hover {
  border-color: #ffb88c;
  color: #ff4500;
  background: #fff7f0;
}
.hero-stage {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 0.75rem;
  flex: 0 0 auto;
}
.flash-hero {
  position: relative;
  isolation: isolate;
  display: flex;
  align-items: flex-end;
  min-height: 11.5rem;
  overflow: hidden;
  border-radius: 18px;
  background: #2b1409;
  color: #fff;
  cursor: pointer;
  box-shadow: var(--shadow-card);
}
.hero-photo {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  z-index: -2;
  transition: transform 0.35s ease;
}
.flash-hero:hover .hero-photo {
  transform: scale(1.04);
}
.flash-hero::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background: linear-gradient(95deg, rgba(24, 10, 4, 0.9) 0%, rgba(28, 12, 5, 0.68) 52%, rgba(28, 12, 5, 0.15) 100%);
}
.hero-brand {
  padding: 1.25rem 1.4rem;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}
.hero-eyebrow {
  display: inline-flex;
  align-self: flex-start;
  background: #ffd100;
  color: #2b1700;
  font-size: 0.72rem;
  font-weight: 800;
  padding: 0.18rem 0.6rem;
  border-radius: 999px;
}
.hero-brand h2 {
  font-size: clamp(1.35rem, 2.8vw, 1.95rem);
  line-height: 1.18;
  margin: 0;
  color: #ffffff;
  letter-spacing: -0.025em;
}
.hero-brand p {
  margin: 0;
  font-size: 0.85rem;
  color: rgba(255, 246, 236, 0.92);
}
.hero-perks {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
  margin-top: 0.2rem;
}
.hero-perks span {
  font-size: 0.72rem;
  font-weight: 600;
  padding: 0.18rem 0.55rem;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(4px);
}
.promo-tiles {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.6rem;
}
.promo-tile {
  border: none;
  border-radius: 16px;
  padding: 0.85rem 0.9rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.45rem;
  text-align: left;
  cursor: pointer;
  box-shadow: var(--shadow-card);
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.promo-tile:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 18px rgba(15, 23, 42, 0.08);
}
.tile-copy {
  display: flex;
  flex-direction: column;
  gap: 0.18rem;
  min-width: 0;
}
.tile-badge {
  align-self: flex-start;
  font-size: 0.65rem;
  font-weight: 800;
  padding: 0.08rem 0.42rem;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.72);
}
.tile-copy strong {
  font-size: 0.96rem;
  color: #1f2329;
}
.tile-copy small {
  font-size: 0.73rem;
  color: #555e6a;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tile-arrow {
  font-size: 1.2rem;
  color: rgba(31, 35, 41, 0.4);
  flex-shrink: 0;
}
.tone-orange { background: linear-gradient(135deg, #fff1e6 0%, #ffd8bd 100%); }
.tone-orange .tile-badge { color: #d93f00; }
.tone-gold { background: linear-gradient(135deg, #fffbe6 0%, #ffe994 100%); }
.tone-gold .tile-badge { color: #9c6500; }
.tone-blue { background: linear-gradient(135deg, #eef6ff 0%, #d4e8ff 100%); }
.tone-blue .tile-badge { color: #0058cc; }
.tone-purple { background: linear-gradient(135deg, #f6f0ff 0%, #e5d4ff 100%); }
.tone-purple .tile-badge { color: #6728c9; }
@media (max-width: 900px) {
  .hero-stage {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 640px) {
  .flash-hero {
    min-height: 8.2rem;
    border-radius: 14px;
  }
  .hero-brand {
    padding: 0.95rem 1rem;
    gap: 0.35rem;
  }
  .hero-brand h2 {
    font-size: 1.2rem;
  }
  .hero-brand p {
    font-size: 0.78rem;
  }
  .promo-tiles {
    gap: 0.48rem;
  }
  .promo-tile {
    padding: 0.68rem 0.75rem;
    border-radius: 13px;
    min-width: 0;
  }
  .tile-copy strong {
    font-size: 0.88rem;
  }
  .tile-copy small {
    font-size: 0.7rem;
  }
}
</style>
