import { readWallet } from './wallet'

export async function closeWithBonusConfirmation(remove) {
  try {
    await remove()
  } catch (error) {
    if (error.code !== 'BONUS_CONFIRMATION_REQUIRED') throw error
    const { bonusBalance } = await readWallet()
    if (!window.confirm(`注销后将永久放弃 ¥${bonusBalance} 赠金，无法恢复。确认放弃并注销吗？`)) return false
    await remove(bonusBalance)
  }
  return true
}
