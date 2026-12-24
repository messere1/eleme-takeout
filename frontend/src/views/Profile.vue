<script setup>
import { closeWithBonusConfirmation } from '@/api/closeWallet'
import { onMounted, reactive, ref } from 'vue'
import { getProfile, updateProfile, deleteAccount } from '@/api/user'
import { getMyMapLocation, updateMyMapLocation } from '@/api/v2/map'
import ImageUploader from '@/components/ImageUploader.vue'
import LocationPickerMap from '@/components/map/LocationPickerMap.vue'
import { session } from '@/utils/session'
import { useRouter } from 'vue-router'

const form = reactive({ nickname: '', phone: '', address: '' })
const username = ref('')
const message = ref('')
const saving = ref(false)
const avatar = ref('')
const userId = ref(null)
const router = useRouter()

async function load() {
  try {
    const me = await getProfile()
    username.value = me.username || ''
    userId.value = me.id
    avatar.value = me.avatarUrl || ''
    form.nickname = me.nickname || ''
    form.phone = me.phone || ''
    form.address = me.address || ''
  } catch (error) {
    message.value = error?.message || '无法加载资料，请稍后重试'
  }
}

async function removeAccount(){
  if(!window.confirm('确认注销账号？注销后无法再申请退款。请先完成订单、处理退款和提现，并清算钱包余额及欠款。')) return
  try{if (!await closeWithBonusConfirmation(deleteAccount)) return;session.clear();router.push('/login')}catch(e){message.value=e?.message||'注销失败'}
}

async function save() {
  message.value = ''
  saving.value = true
  try {
    await updateProfile({
      nickname: form.nickname.trim(),
      phone: form.phone.trim(),
      address: form.address.trim(),
    })
    message.value = '已保存'
  } catch (error) {
    message.value = error?.message || '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

function onUserLocationSaved(saved) {
  if (saved?.address) form.address = saved.address
}

onMounted(load)
</script>

<template>
  <section class="profile-page">
    <RouterLink to="/profile" class="back-link" data-testid="profile-back">← 返回我的</RouterLink>
    <h2>个人资料</h2>
    <p v-if="username" class="account-line">账号：{{ username }}</p>

    <ImageUploader
      v-model="avatar"
      target-type="USER_AVATAR"
      :target-id="userId"
      shape="round"
      placeholder="头像"
      upload-label="上传头像"
      replace-label="更换头像"
      input-testid="profile-avatar-input"
      @message="message = $event"
    />

    <div class="field">
      <label for="profile-nickname">昵称</label>
      <el-input
        id="profile-nickname"
        v-model="form.nickname"
        data-testid="profile-nickname"
        placeholder="昵称（最多 30 字）"
        maxlength="30"
      />
    </div>

    <div class="field">
      <label for="profile-phone">手机号</label>
      <el-input
        id="profile-phone"
        v-model="form.phone"
        data-testid="profile-phone"
        placeholder="11 位手机号"
        maxlength="11"
      />
    </div>

    <div class="field">
      <label for="profile-address">收货地址</label>
      <el-input
        id="profile-address"
        v-model="form.address"
        data-testid="profile-address"
        placeholder="收货地址（最多 255 字）"
        maxlength="255"
      />
    </div>

    <LocationPickerMap
      title="收货地址地图选点"
      :initial-address="form.address"
      :load-fn="getMyMapLocation"
      :save-fn="updateMyMapLocation"
      @saved="onUserLocationSaved"
    />

    <p v-if="message" data-testid="profile-message" role="status" class="profile-message">
      {{ message }}
    </p>

    <el-button
      type="primary"
      data-testid="profile-save"
      class="save-btn"
      :disabled="saving"
      @click="save"
    >
      {{ saving ? '保存中…' : '保存修改' }}
    </el-button>

    <div class="danger-zone">
      <div class="danger-copy">
        <strong>账号安全与注销</strong>
        <p>注销后将清空账号资料，如有剩余钱包赠金需二次核对确认。</p>
      </div>
      <button class="delete-account" data-testid="profile-delete" @click="removeAccount">注销账号</button>
    </div>
  </section>
</template>

<style scoped>
.profile-page {
  max-width: 34rem;
  margin: 1rem auto 2.5rem;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.65rem 1.8rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.profile-page h2 {
  margin: 0;
  font-size: 1.25rem;
  font-weight: 600;
}
.back-link {
  color: #888;
  text-decoration: none;
  font-size: 0.85rem;
}
.back-link:hover {
  color: var(--brand, #f60);
}
.account-line {
  margin: 0;
  color: #999;
  font-size: 0.85rem;
}
.danger-zone {
  margin-top: 0.5rem;
  padding: 0.95rem 1.05rem;
  border-radius: 12px;
  background: #fff7f6;
  border: 1px solid #ffdcd6;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
  flex-wrap: wrap;
}
.danger-copy strong {
  display: block;
  font-size: 0.88rem;
  color: #a82414;
}
.danger-copy p {
  margin: 0.18rem 0 0;
  font-size: 0.78rem;
  color: #8c4b44;
}
.delete-account {
  border: 1px solid #f5b7ae;
  background: #ffffff;
  color: #cf1322;
  border-radius: 999px;
  padding: 0.42rem 0.95rem;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}
.delete-account:hover {
  background: #fff0ee;
}
.v2-link {
  display: flex;
  align-items: center;
  justify-content: center;
  text-align: center;
  text-decoration: none;
  border-radius: 12px;
  padding: 0.7rem 0.4rem;
  background: #fff6f2;
  color: #ff5a1f;
  font-size: 0.84rem;
  font-weight: 600;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
}
.field label {
  font-size: 0.85rem;
  color: #666;
}
.field :deep(.el-input) {
  width: 100%;
}
.profile-message {
  margin: 0;
  color: #ff6a00;
  font-weight: 600;
}
.save-btn {
  align-self: flex-start;
}
.delete-account{align-self:flex-start;border:0;background:transparent;color:#c0392b;cursor:pointer}
@media (max-width: 520px) {
  .profile-page {
    padding: 1rem;
  }
}
</style>
