export const colors = {
  background: '#080C16',
  backgroundElevated: '#10192B',
  surface: 'rgba(255,255,255,0.055)',
  surfaceMuted: 'rgba(255,255,255,0.035)',
  border: 'rgba(255,255,255,0.12)',
  borderStrong: 'rgba(255,255,255,0.2)',

  navy: '#080C16',
  navyMuted: '#0E1524',

  textPrimary: '#F4F7FF',
  textSecondary: 'rgba(244,247,255,0.72)',
  textMuted: 'rgba(244,247,255,0.58)',
  textOnPrimary: '#FFFFFF',
  textOnNavy: 'rgba(255,255,255,0.72)',

  primary: '#2F7BFF',
  primaryDark: '#8AB9FF',
  primarySoft: 'rgba(47,123,255,0.16)',

  cyan: '#22D3EE',
  cyanSoft: 'rgba(34,211,238,0.16)',
  violet: '#8B5CF6',

  medicine: '#8F72FF',
  medicineSoft: 'rgba(143,114,255,0.16)',
  medicineDark: '#C3B4FF',

  blood: '#FF5D73',
  bloodSoft: 'rgba(255,93,115,0.16)',
  bloodDark: '#FF9FAE',

  water: '#22C3EE',
  waterSoft: 'rgba(34,195,238,0.16)',
  waterDark: '#7FE0FA',

  assistant: '#20E3B2',
  assistantSoft: 'rgba(32,227,178,0.16)',
  assistantDark: '#7BF4D6',

  warning: '#FFB020',
  warningSoft: 'rgba(255,176,32,0.16)',
  warningDark: '#FFCB66',
  danger: '#FF5D73',
  dangerSoft: 'rgba(255,93,115,0.16)',
  success: '#20E3B2',
  successDark: '#7BF4D6',
  successSoft: 'rgba(32,227,178,0.16)',

  shadow: 'rgba(0,0,0,0.45)',
};

export const gradients = {
  brand: ['#2F7BFF', '#20E3B2'],
  hero: ['#080C16', '#0E1E3D', '#123A5E'],
  score: ['#20E3B2', '#0FBF95'],
  medicine: ['#A98BFF', '#7C5CFC'],
  blood: ['#FF8095', '#E23A54'],
  water: ['#5FD4F5', '#1596C7'],
  assistant: ['#4CF2C8', '#0FBF95'],
};

/** Darker than the icon gradients so white button text keeps at least 4.5:1 contrast. */
export const buttonGradients = {
  primary: ['#2563EB', '#1D4FD0'],
  medicine: ['#7350F2', '#5F3FDB'],
  blood: ['#CF2F4A', '#B3203A'],
  water: ['#0B76A3', '#0A6288'],
  assistant: ['#0B7A62', '#096650'],
  light: ['#FFFFFF', '#E9F0FF'], // on coloured cards, with dark text
};

/** Soft background and readable text colour for each part of the app. */
export const tones = {
  primary: { soft: colors.primarySoft, text: colors.primaryDark, solid: colors.primary, gradient: gradients.brand },
  medicine: { soft: colors.medicineSoft, text: colors.medicineDark, solid: colors.medicine, gradient: gradients.medicine },
  blood: { soft: colors.bloodSoft, text: colors.bloodDark, solid: colors.blood, gradient: gradients.blood },
  water: { soft: colors.waterSoft, text: colors.waterDark, solid: colors.water, gradient: gradients.water },
  assistant: { soft: colors.assistantSoft, text: colors.assistantDark, solid: colors.assistant, gradient: gradients.assistant },
};
