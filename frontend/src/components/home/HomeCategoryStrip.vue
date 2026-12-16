<script setup>
// 金刚区：经营品类横向导航，滚轮在未到两端时转为横向滚动。
import { categoryPhoto } from '@/utils/foodPhotos'
import { scrollHorizontallyOnWheel } from '@/utils/scroll'

defineProps({
  categories: { type: Array, default: () => [] },
  activeCategoryId: { type: [Number, String], default: null },
})

const emit = defineEmits(['select'])
</script>

<template>
  <section class="channel-card">
    <div class="channel" data-testid="home-channel" @wheel="scrollHorizontallyOnWheel">
      <button
        v-for="item in categories"
        :key="item.id"
        class="channel-chip"
        :class="{ active: activeCategoryId === item.id }"
        :data-testid="`home-category-${item.id}`"
        @click="emit('select', item.id)"
      >
        <span class="chip-emoji" aria-hidden="true">
          <img v-if="categoryPhoto(item.name)" :src="categoryPhoto(item.name)" alt="" loading="lazy" />
          <template v-else>{{ item.emoji }}</template>
        </span>
        <span class="chip-label">{{ item.displayName }}</span>
      </button>
    </div>
  </section>
</template>

<style scoped>
.channel-card {
  background: #ffffff;
  border-radius: 18px;
  padding: 0.7rem 0.65rem;
  border: 1px solid var(--border-soft);
  box-shadow: var(--shadow-card);
  flex: 0 0 auto;
}
.channel {
  display: flex;
  gap: 0.4rem;
  overflow: auto hidden;
  scrollbar-width: none;
}
.channel-chip {
  flex: 1 0 5.3rem;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.42rem;
  padding: 0.5rem 0.25rem;
  border: 1.5px solid transparent;
  border-radius: 14px;
  background: transparent;
  color: var(--text-primary);
  cursor: pointer;
  white-space: nowrap;
  font-weight: 600;
  font-size: 0.8rem;
  transition: all 0.15s ease;
}
.channel-chip:hover {
  background: #fff6f0;
}
.channel-chip.active {
  background: #fff2e8;
  border-color: #ff6a00;
  color: #e64500;
}
.chip-emoji {
  display: grid;
  place-items: center;
  width: 3.35rem;
  height: 3.35rem;
  overflow: hidden;
  border-radius: 50%;
  background: #f8f2ec;
  font-size: 1.55rem;
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.08);
}
.channel-chip.active .chip-emoji {
  box-shadow: 0 0 0 2px #ff5500;
}
.chip-emoji img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.chip-label {
  font-size: 0.79rem;
}
@media (max-width: 640px) {
  .channel-card {
    padding: 0.55rem 0.4rem;
    border-radius: 14px;
  }
  .channel {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 0.3rem 0.15rem;
    overflow: visible;
  }
  .channel-chip {
    flex: none;
    min-width: 0;
    padding: 0.38rem 0.15rem;
    gap: 0.3rem;
    border-radius: 10px;
  }
  .chip-emoji {
    width: 2.75rem;
    height: 2.75rem;
    font-size: 1.35rem;
  }
  .chip-label {
    font-size: 0.73rem;
  }
}
</style>
