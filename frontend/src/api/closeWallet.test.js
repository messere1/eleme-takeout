import { expect, it, vi } from 'vitest'
import { closeWithBonusConfirmation } from './closeWallet'
vi.mock('./wallet', () => ({ readWallet: async () => ({ bonusBalance: '18.00' }) }))

it.each([true, false])('放弃赠金需要明确确认 %s', async accepted => {
  const confirm = vi.spyOn(window,'confirm').mockReturnValue(accepted)
  const remove = vi.fn().mockRejectedValueOnce({ code: 'BONUS_CONFIRMATION_REQUIRED' }).mockResolvedValue({})
  try {
    expect(await closeWithBonusConfirmation(remove)).toBe(accepted)
    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('18.00'))
    expect(remove).toHaveBeenCalledTimes(accepted ? 2 : 1)
    if (accepted) expect(remove).toHaveBeenLastCalledWith('18.00')
  } finally { confirm.mockRestore() }
})
