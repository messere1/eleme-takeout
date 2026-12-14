<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { login as apiLogin, register as apiRegister } from '@/api/auth'
import { registerMerchant, listBusinessCategories } from '@/api/merchant'
import { registerRider } from '@/api/rider'
import { session } from '@/utils/session'
import { foodPhoto } from '@/utils/foodPhotos'

const router = useRouter()

const PHONE_RE = /^1[3-9]\d{9}$/
const PASSWORD_RE = /^(?=.*[A-Za-z])(?=.*\d).{8,64}$/

const ROLES = [
  { value: 'CUSTOMER', label: '顾客', desc: '注册后即可下单点餐，享受满减与积分' },
  { value: 'MERCHANT', label: '商家', desc: '开店入驻，快速上线菜单并接收订单' },
  { value: 'RIDER', label: '骑手', desc: '加入配送团队，灵活接单配送' },
]

const form = reactive({
  role: 'CUSTOMER',
  username: '',
  merchantName: '',
  riderName: '',
  phone: '',
  password: '',
  businessScope: '',
  shopAddress: '',
})
const businessCategories = ref([])
const errorMessage = ref('')
const submitting = ref(false)

function currentRoleDesc() {
  return ROLES.find((r) => r.value === form.role)?.desc || '注册成功后将自动登录'
}

function invalidMessage() {
  if (!PHONE_RE.test(form.phone.trim())) return '手机号格式不正确'
  if (!PASSWORD_RE.test(form.password)) return '密码需 8~64 位且包含字母和数字'
  if (form.role === 'CUSTOMER') {
    const username = form.username.trim()
    if (username.length < 3 || username.length > 30) return '用户名需 3~30 个字符'
  } else if (form.role === 'RIDER') {
    const name = form.riderName.trim()
    if (name.length < 2 || name.length > 50) return '骑手姓名需 2~50 个字符'
  } else {
    const name = form.merchantName.trim()
    if (!name || name.length > 50) return '请输入商家名称（最多 50 字）'
    if (!form.businessScope.trim()) return '请输入经营范围'
    if (form.shopAddress.trim().length < 5) return '请输入完整店铺地址'
  }
  return ''
}

const HOME_BY_ROLE = { MERCHANT: '/merchant', ADMIN: '/admin', RIDER: '/rider' }

async function autoLogin(phone, password, role) {
  const data = await apiLogin({ account: phone, password, role })
  const finalRole = data.role || role
  session.save({ token: data.token, role: finalRole })
  router.push(HOME_BY_ROLE[finalRole] || '/')
}

async function submit() {
  errorMessage.value = ''
  const invalid = invalidMessage()
  if (invalid) {
    errorMessage.value = invalid
    return
  }

  const phone = form.phone.trim()
  const password = form.password
  submitting.value = true
  try {
    if (form.role === 'CUSTOMER') {
      await apiRegister({ username: form.username.trim(), phone, password })
    } else if (form.role === 'RIDER') {
      await registerRider({ riderName: form.riderName.trim(), phone, password })
    } else {
      const data = await registerMerchant({
        merchantName: form.merchantName.trim(),
        phone,
        password,
        businessScope: form.businessScope.trim(),
        shopAddress: form.shopAddress.trim(),
      })
      session.saveShop({
        merchantId: data.id,
        shopId: data.shopId,
        merchantName: data.merchantName,
        merchantPhone: form.phone,
        businessScope: form.businessScope.trim(),
      })
    }
    await autoLogin(phone, password, form.role)
  } catch (error) {
    errorMessage.value = error?.message || '注册失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  try {
    businessCategories.value = await listBusinessCategories()
  } catch {
    businessCategories.value = ['快餐便当', '小吃炸物', '奶茶饮品', '汉堡披萨', '日韩料理', '烧烤夜宵', '甜品烘焙', '健康轻食'].map((name) => ({ name }))
  }
})
</script>

<template>
  <div class="auth-shell">
    <aside class="auth-visual" aria-hidden="true">
      <img :src="foodPhoto('fruit-tea')" alt="" class="visual-img" />
      <div class="visual-overlay">
        <span class="visual-badge">新用户注册</span>
        <h3>一分钟完成注册，开启便捷点餐</h3>
        <p>注册完成后系统将自动为您登录并跳转至对应工作台。</p>
        <ul class="visual-points">
          <li>顾客端：浏览周边门店、在线下单与实时评价</li>
          <li>商家端：自助管理菜单库存、快速接单与售后处理</li>
          <li>骑手端：查看附近待配送订单，一键接单送达</li>
        </ul>
      </div>
    </aside>

    <section class="auth-card">
      <header class="card-head">
        <h2>创建账号</h2>
        <p class="card-tip">{{ currentRoleDesc() }}</p>
      </header>

      <div class="field">
        <label for="register-role">注册身份</label>
        <div class="role-tabs" role="tablist" aria-label="选择注册身份">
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
          id="register-role"
          v-model="form.role"
          data-testid="register-role"
          class="sr-only"
          tabindex="-1"
        >
          <option value="CUSTOMER">我是顾客</option>
          <option value="MERCHANT">我是商家</option>
          <option value="RIDER">我是骑手</option>
        </select>
      </div>

      <template v-if="form.role === 'CUSTOMER'">
        <div class="field">
          <label for="register-username">用户名</label>
          <el-input
            id="register-username"
            v-model="form.username"
            data-testid="register-username"
            class="auth-input"
            size="large"
            placeholder="3~30 个字符"
            maxlength="30"
          />
        </div>
      </template>
      <template v-else-if="form.role === 'RIDER'">
        <div class="field">
          <label for="register-rider-name">骑手姓名</label>
          <el-input
            id="register-rider-name"
            v-model="form.riderName"
            data-testid="register-rider-name"
            class="auth-input"
            size="large"
            placeholder="2~50 个字符"
            maxlength="50"
          />
        </div>
      </template>
      <template v-else>
        <div class="field">
          <label for="register-merchant-name">商家名称</label>
          <el-input
            id="register-merchant-name"
            v-model="form.merchantName"
            data-testid="register-merchant-name"
            class="auth-input"
            size="large"
            placeholder="最多 50 字"
            maxlength="50"
          />
        </div>
      </template>

      <div class="field">
        <label for="register-phone">手机号</label>
        <el-input
          id="register-phone"
          v-model="form.phone"
          data-testid="register-phone"
          class="auth-input"
          size="large"
          placeholder="11 位手机号"
          maxlength="11"
        />
      </div>

      <div class="field">
        <label for="register-password">登录密码</label>
        <el-input
          id="register-password"
          v-model="form.password"
          type="password"
          data-testid="register-password"
          class="auth-input"
          size="large"
          placeholder="8~64 位，须包含字母和数字"
          show-password
        />
      </div>

      <template v-if="form.role === 'MERCHANT'">
        <div class="field">
          <label for="register-scope">经营类别</label>
          <el-input
            id="register-scope"
            v-model="form.businessScope"
            data-testid="register-scope"
            class="auth-input"
            size="large"
            list="merchant-scope-list"
            placeholder="选择或输入经营类别，如：快餐便当"
            maxlength="100"
          />
          <datalist id="merchant-scope-list">
            <option v-for="item in businessCategories" :key="item.id || item.name" :value="item.name"></option>
          </datalist>
        </div>
        <div class="field">
          <label for="register-shop-address">店铺地址</label>
          <el-input
            id="register-shop-address"
            v-model="form.shopAddress"
            data-testid="register-shop-address"
            class="auth-input"
            size="large"
            placeholder="请输入完整门店地址"
            maxlength="255"
          />
        </div>
      </template>

      <p v-if="errorMessage" data-testid="register-error" role="alert" class="form-error">
        {{ errorMessage }}
      </p>

      <el-button
        type="primary"
        data-testid="register-submit"
        class="submit-btn"
        :disabled="submitting"
        @click="submit"
      >
        {{ submitting ? '注册中…' : '注册并登录' }}
      </el-button>

      <div class="switch-row">
        <span>已有账号？</span>
        <RouterLink to="/login">返回登录</RouterLink>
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
  min-height: 31rem;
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
  background: linear-gradient(180deg, rgba(18, 12, 8, 0.16) 0%, rgba(18, 12, 8, 0.76) 55%, rgba(18, 12, 8, 0.92) 100%);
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
  padding: 2rem 2.1rem;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 0.95rem;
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
  gap: 0.38rem;
}
.field label {
  font-size: 0.84rem;
  font-weight: 500;
  color: var(--text-secondary);
}
.role-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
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
  margin-top: 0.2rem;
}
.switch-row {
  text-align: center;
  margin-top: 0.25rem;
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
