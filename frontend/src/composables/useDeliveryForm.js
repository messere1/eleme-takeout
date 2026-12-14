// 收货信息表单 composable：资料回填 + 统一校验 + 载荷构造。
// Cart.vue 与 Shop.vue 点单面板共用，避免两份校验漂移。
import { ref } from 'vue'
import { getProfile } from '@/api/user'
import { buildDeliveryPayload, validateDelivery } from '@/domain/delivery'
import { errorMessage, isAuthError } from '@/utils/errors'

export function useDeliveryForm() {
  const recipient = ref('')
  const contact = ref('')
  const address = ref('')

  async function seedFromProfile() {
    try {
      const me = await getProfile()
      if (me?.address) address.value = me.address
      if (me?.username) recipient.value = me.username
      if (me?.phone) contact.value = me.phone
    } catch {
      // 未填资料则让用户手动输入
    }
  }

  function validate() {
    return validateDelivery({
      recipient: recipient.value,
      contact: contact.value,
      address: address.value,
    })
  }

  function payload({ shopId, saveToProfile = false } = {}) {
    return buildDeliveryPayload({
      shopId,
      recipient: recipient.value,
      contact: contact.value,
      address: address.value,
      saveToProfile,
    })
  }

  return { recipient, contact, address, seedFromProfile, validate, payload }
}

/** 下单流程共用：处理登录失效跳转与错误提示。 */
export function orderErrorMessage(error, fallback, router) {
  if (isAuthError(error)) {
    router.push('/login')
    return null
  }
  return errorMessage(error, fallback)
}
