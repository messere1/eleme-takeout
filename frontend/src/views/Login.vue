<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { login } from '@/api/auth'
import { session } from '@/utils/session'
import { foodPhoto } from '@/utils/foodPhotos'

const router = useRouter()

const ROLES = [
  { value: 'CUSTOMER', label: '顾客', desc: '点餐下单、查看配送与订单' },
  { value: 'MERCHANT', label: '商家', desc: '管理门店、菜品与接单履约' },
  { value: 'RIDER', label: '骑手', desc: '抢单配送、更新送达状态' },
  { value: 'ADMIN', label: '管理员', desc: '平台账号、规则与售后管理' },
]

const form = reactive({ account: '', password: '', role: 'CUSTOMER' })
const errorMessage = ref('')
const submitting = ref(false)

function currentRoleDesc() {
  return ROLES.find((r) => r.value === form.role)?.desc || ''
}

async function submit() {
  errorMessage.value = ''
  const account = form.account.trim()
  if (!account || !form.password) {
    errorMessage.value = '请输入账号和密码'
    return
  }

  submitting.value = true
  try {
    const data = await login({
      account,
      password: form.password,
      role: form.role,
    })
    const role = data.role || form.role
    session.save({ token: data.token, role })
    router.push({ MERCHANT: '/merchant', ADMIN: '/admin', RIDER: '/rider' }[role] || '/')
  } catch (error) {
    errorMessage.value = error?.message || '登录失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="auth-shell">
    <aside class="auth-visual" aria-hidden="true">
      <img :src="foodPhoto('hero')" alt="" class="visual-img" />
      <div class="visual-overlay">
        <span class="visual-badge">校园外卖</span>
        <h3>热食现做，送达更快一步</h3>
        <p>覆盖北洋园与周边商圈多家合作门店，支持在线下单、实时配送追踪与便捷售后。</p>
        <ul class="visual-points">
          <li>26 家精选门店，涵盖简餐、茶饮、烧烤与烘焙</li>
          <li>下单支持钱包余额、VIP 授信与积分抵扣</li>
          <li>顾客、商家、骑手多端协同履约</li>
        </ul>
      </div>
    </aside>

    <section class="auth-card">
      <header class="card-head">
        <h2>账号登录</h2>
        <p class="card-tip">{{ currentRoleDesc() }}</p>
      </header>

      <div class="field">
        <label for="login-role">登录身份</label>
        <div class="role-tabs" role="tablist" aria-label="选择登录身份">
          <button
            v-for="item in ROLES"
            :key="item.value"
            type="button"
            role="tab"
            class="role-tab"
            :class="{ active: form.role === item.value }"
            :aria-selected="form.role === item.value"
            @click="form.role = item.value"
          >{{ item.label }}</button>
        </div>
        <select
          id="login-role"
          v-model="form.role"
          data-testid="login-role"
          class="sr-only"
          tabindex="-1"
        >
          <option value="CUSTOMER">我是顾客</option>
          <option value="MERCHANT">我是商家</option>
          <option value="ADMIN">我是管理员</option>
          <option value="RIDER">我是骑手</option>
        </select>
      </div>

      <div class="field">
        <label for="login-account">账号</label>
        <el-input
          id="login-account"
          v-model="form.account"
          data-testid="login-account"
          class="auth-input"
          size="large"
          placeholder="请输入手机号或用户名"
          @keyup.enter="submit"
        />
      </div>

      <div class="field">
        <label for="login-password">密码</label>
        <el-input
          id="login-password"
          v-model="form.password"
          type="password"
          data-testid="login-password"
          class="auth-input"
          size="large"
          placeholder="请输入登录密码"
          show-password
          @keyup.enter="submit"
        />
      </div>

      <p v-if="errorMessage" data-testid="login-error" role="alert" class="form-error">
        {{ errorMessage }}
      </p>

      <el-button
        type="primary"
        data-testid="login-submit"
        class="submit-btn"
        :disabled="submitting"
        @click="submit"
      >
        {{ submitting ? '登录中…' : '立即登录' }}
      </el-button>

      <div class="switch-row">
        <span>还没有账号？</span>
        <RouterLink to="/register">立即注册</RouterLink>
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-shell {
  max-width: 56rem;
  margin: 1.5rem auto 2.5rem;
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  background: #ffffff;
  border-radius: 20px;
  overflow: hidden;
  border: 1px solid var(--border-soft);
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.07);
}
.auth-visual {
  position: relative;
  min-height: 29rem;
  background: #22140c;
  color: #ffffff;
  display: flex;
  align-items: flex-end;
}
.visual-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.visual-overlay {
  position: relative;
  z-index: 1;
  width: 100%;
  height: 100%;
  padding: 2rem 1.8rem;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  gap: 0.7rem;
  background: linear-gradient(180deg, rgba(18, 12, 8, 0.18) 0%, rgba(18, 12, 8, 0.78) 55%, rgba(18, 12, 8, 0.92) 100%);
}
.visual-badge {
  align-self: flex-start;
  background: var(--brand-gold);
  color: #241600;
  font-size: 0.74rem;
  font-weight: 600;
  padding: 0.18rem 0.6rem;
  border-radius: 999px;
}
.visual-overlay h3 {
  margin: 0;
  font-size: 1.45rem;
  line-height: 1.3;
  color: #ffffff;
  font-weight: 600;
}
.visual-overlay p {
  margin: 0;
  font-size: 0.86rem;
  line-height: 1.6;
  color: rgba(255, 248, 240, 0.86);
}
.visual-points {
  margin: 0.35rem 0 0;
  padding-left: 1.1rem;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  font-size: 0.8rem;
  color: rgba(255, 248, 240, 0.8);
}

.auth-card {
  padding: 2.2rem 2.1rem;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 1.05rem;
}
.card-head h2 {
  margin: 0;
  font-size: 1.4rem;
  font-weight: 600;
}
.card-tip {
  margin: 0.3rem 0 0;
  color: var(--text-muted);
  font-size: 0.84rem;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 0.42rem;
}
.field label {
  font-size: 0.84rem;
  font-weight: 500;
  color: var(--text-secondary);
}
.role-tabs {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 0.35rem;
  background: #f3f5f8;
  padding: 0.28rem;
  border-radius: 10px;
}
.role-tab {
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.84rem;
  font-weight: 500;
  padding: 0.44rem 0.25rem;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.role-tab.active {
  background: #ffffff;
  color: var(--brand-primary);
  font-weight: 600;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.08);
}
.auth-input,
.auth-input :deep(.el-input) {
  width: 100%;
}
.form-error {
  margin: 0;
  padding: 0.55rem 0.8rem;
  border-radius: 10px;
  background: #fff3f0;
  border: 1px solid #ffd5cc;
  color: #cf341c;
  font-size: 0.84rem;
}
.submit-btn {
  width: 100%;
  height: 44px;
  font-size: 0.96rem;
  margin-top: 0.25rem;
}
.switch-row {
  text-align: center;
  margin-top: 0.35rem;
  color: var(--text-muted);
  font-size: 0.86rem;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.3rem;
}
.switch-row a {
  color: var(--brand-primary);
  text-decoration: none;
  font-weight: 600;
}
.switch-row a:hover {
  text-decoration: underline;
}

@media (max-width: 780px) {
  .auth-shell {
    grid-template-columns: 1fr;
    max-width: 28rem;
  }
  .auth-visual {
    display: none;
  }
  .auth-card {
    padding: 1.75rem 1.4rem;
  }
}
</style>
