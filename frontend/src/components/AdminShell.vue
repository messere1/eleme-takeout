<script setup>
// 管理端公共外壳：标题 + 跨页导航。各管理页共用一致的视觉与移动端布局。
defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
})

const links = [
  { to: '/admin', label: '用户/商家', key: 'base' },
  { to: '/admin/wallet', label: '钱包规则', key: 'wallet' },
  { to: '/admin/points', label: '积分规则', key: 'points' },
  { to: '/admin/refunds', label: '退款审批', key: 'refunds' },
  { to: '/admin/monitor', label: '监控告警', key: 'monitor' },
]
</script>

<template>
  <section class="admin-shell">
    <header class="admin-head">
      <div>
        <h2>{{ title }}</h2>
        <p v-if="subtitle" class="admin-sub">{{ subtitle }}</p>
      </div>
    </header>
    <nav class="admin-nav">
      <RouterLink v-for="link in links" :key="link.key" :to="link.to" class="admin-nav-link">{{ link.label }}</RouterLink>
    </nav>
    <slot />
  </section>
</template>

<style scoped>
.admin-shell {
  max-width: 60rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
}
.admin-head h2 {
  margin: 0;
  font-size: 1.25rem;
}
.admin-sub {
  margin: 0.2rem 0 0;
  color: #aaa;
  font-size: 0.85rem;
}
.admin-nav {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.admin-nav-link {
  text-decoration: none;
  border: 1px solid var(--border-line);
  background: #ffffff;
  border-radius: 999px;
  padding: 0.38rem 1rem;
  color: var(--text-secondary);
  font-size: 0.84rem;
  font-weight: 500;
}
.admin-nav-link.router-link-active {
  background: var(--brand-gradient);
  border-color: transparent;
  color: #ffffff;
  font-weight: 600;
}
</style>
