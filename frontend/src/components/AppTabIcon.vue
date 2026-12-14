<script setup>
// 底部导航图标：集中维护各角色导航用到的线性图标。
defineProps({
  name: { type: String, required: true },
})
</script>

<template>
  <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true">
    <template v-if="name === 'home'">
      <path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z" />
    </template>
    <template v-else-if="name === 'cart'">
      <circle cx="9" cy="20" r="1.5" /><circle cx="18" cy="20" r="1.5" />
      <path d="M3 4h2l2.4 11h11.2l2-8H6.5" />
    </template>
    <template v-else-if="name === 'orders'">
      <rect x="5" y="3" width="14" height="18" rx="2" />
      <path d="M9 8h6M9 12h6M9 16h4" />
    </template>
    <template v-else-if="name === 'messages'">
      <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" />
    </template>
    <template v-else-if="name === 'profile'">
      <circle cx="12" cy="8" r="4" /><path d="M4 20a8 8 0 0 1 16 0" />
    </template>
    <template v-else-if="name === 'shop'">
      <path d="M3 9 5 4h14l2 5M4 9h16v11H4z" /><path d="M9 20v-6h6v6" />
    </template>
    <template v-else-if="name === 'products'">
      <path d="M4 6h16M4 12h16M4 18h10" />
    </template>
    <template v-else-if="name === 'refunds'">
      <path d="M9 14 4 9l5-5" /><path d="M20 20v-7a4 4 0 0 0-4-4H4" />
    </template>
    <template v-else-if="name === 'admin'">
      <path d="M12 3 4 7v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V7l-8-4Z" />
    </template>
    <template v-else-if="name === 'rider'">
      <circle cx="6.5" cy="17.5" r="2.5" /><circle cx="17.5" cy="17.5" r="2.5" />
      <path d="M9 17.5h5l2-6.5h-4l-1-3H7" />
    </template>
  </svg>
</template>
