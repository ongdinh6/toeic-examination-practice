/** Animal icons; the keys match auth.Avatars on the backend. */
export const AVATARS: Record<string, { emoji: string; name: string }> = {
  dog: { emoji: '🐶', name: 'Cún' },
  cat: { emoji: '🐱', name: 'Mèo' },
  fox: { emoji: '🦊', name: 'Cáo' },
  panda: { emoji: '🐼', name: 'Gấu trúc' },
  koala: { emoji: '🐨', name: 'Koala' },
  tiger: { emoji: '🐯', name: 'Hổ' },
  lion: { emoji: '🦁', name: 'Sư tử' },
  rabbit: { emoji: '🐰', name: 'Thỏ' },
  bear: { emoji: '🐻', name: 'Gấu' },
  frog: { emoji: '🐸', name: 'Ếch' },
  monkey: { emoji: '🐵', name: 'Khỉ' },
  penguin: { emoji: '🐧', name: 'Chim cánh cụt' },
  owl: { emoji: '🦉', name: 'Cú' },
  turtle: { emoji: '🐢', name: 'Rùa' },
  unicorn: { emoji: '🦄', name: 'Kỳ lân' },
  octopus: { emoji: '🐙', name: 'Bạch tuộc' },
  dolphin: { emoji: '🐬', name: 'Cá heo' },
  giraffe: { emoji: '🦒', name: 'Hươu cao cổ' },
  elephant: { emoji: '🐘', name: 'Voi' },
  hedgehog: { emoji: '🦔', name: 'Nhím' },
}

export const avatarEmoji = (key: string | null | undefined) => (key && AVATARS[key]?.emoji) || '🐾'
