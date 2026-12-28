import { NativeModules } from 'react-native'

const { AudioDspModule } = NativeModules

export type LoudnessMode = 'gentle' | 'standard' | 'strong'
export type ReverbPreset =
  | 'bright_hall'
  | 'cardiod_35_10_spread'
  | 'cinema_diningroom'
  | 'dining_living_true_stereo'
  | 'feedback_spring'
  | 'living_bedroom_leveled'
  | 'matrix_1'
  | 'matrix_2'
  | 's2_r4_bd'
  | 's3_r1_bd'
  | 'spreader50_65ms'
  | 'telephone'
  | 'tim_omni_35_10_magnetic'
export type SurroundMode = 'orbit' | 'wide'

export const DEFAULT_EQ_BANDS: number[] = [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]

export const EQ_BAND_LABELS = ['31', '62', '125', '250', '500', '1k', '2k', '4k', '8k', '16k'] as const

export interface EqPresetItem {
  id: string
  name: string
  bands: number[]
}

export const EQ_PRESETS: EqPresetItem[] = [
  { id: 'builtin-flat', name: '原声归零', bands: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] },
  { id: 'lx-pop', name: '流行', bands: [6, 5, -3, -2, 5, 4, -4, -3, 6, 4] },
  { id: 'lx-dance', name: '舞曲', bands: [4, 3, -4, -6, 0, 0, 3, 4, 4, 5] },
  { id: 'lx-rock', name: '摇滚', bands: [7, 6, 2, 1, -3, -4, 2, 1, 4, 5] },
  { id: 'lx-electronic', name: '电子乐', bands: [6, 5, 0, -5, -4, 0, 6, 8, 8, 7] },
  { id: 'lx-subwoofer', name: '重低音', bands: [8, 7, 5, 4, 0, 0, 0, 0, 0, 0] },
  { id: 'lx-vocal', name: '纯人声', bands: [-5, -6, -4, -3, 3, 4, 5, 4, -3, -3] },
  { id: 'lx-classical', name: '古典', bands: [6, 7, 1, 2, -1, 1, -4, -6, -7, -8] },
  { id: 'lx-slow', name: '慢歌', bands: [5, 4, 2, 0, -2, 0, 3, 6, 7, 8] },
  { id: 'lx-soft', name: '轻柔', bands: [-5, -5, -4, -4, 3, 2, 4, 4, 0, 0] },
  { id: 'builtin-soft', name: '柔和去刺耳', bands: [1, 1.5, 2, 1.5, 0, 0, -2, -4.5, -7, -6] },
  { id: 'builtin-vocal', name: '温暖人声', bands: [-2, -1, 1.5, 3, 3.5, 4.5, 3, 1, -2, -1.5] },
  { id: 'builtin-bass', name: '低音加厚', bands: [7, 6.5, 4.5, 2, -1, -1, 0, 1, 1.5, 1] },
  { id: 'builtin-clear', name: '清澈通透', bands: [-1.5, -1, -3, -3.5, 0, 2, 4, 5, 4.5, 5.5] },
  { id: 'builtin-night', name: '深夜护耳', bands: [-4.5, -3.5, 0, 1.5, 2, 2.5, 0, -3, -6, -5.5] },
  { id: 'scene-acg', name: '二次元女声', bands: [-1, 0.5, -1, -2, 1.5, 4, 4.5, 3, -3.5, 2.5] },
  { id: 'scene-cinema', name: '影院大片', bands: [6.5, 5.5, 2.5, -1.5, -2, 2, 3, 2, 2.5, 1.5] },
  { id: 'scene-fps', name: '听声辨位', bands: [-6, -5, -3, 0, 1.5, 2.5, 5, 6.5, 4.5, 1.5] },
]

export const REVERB_PRESETS: Array<{ id: ReverbPreset, name: string, wet: number, roomSize: number }> = [
  { id: 'bright_hall', name: '大厅', wet: 0.42, roomSize: 0.82 },
  { id: 'cardiod_35_10_spread', name: '心形扩散', wet: 0.38, roomSize: 0.72 },
  { id: 'cinema_diningroom', name: '电影院', wet: 0.36, roomSize: 0.70 },
  { id: 'dining_living_true_stereo', name: '餐厅', wet: 0.32, roomSize: 0.58 },
  { id: 'feedback_spring', name: '反馈弹簧', wet: 0.46, roomSize: 0.76 },
  { id: 'living_bedroom_leveled', name: '卫生间', wet: 0.44, roomSize: 0.50 },
  { id: 'matrix_1', name: '矩阵混响（1）', wet: 0.40, roomSize: 0.74 },
  { id: 'matrix_2', name: '矩阵混响（2）', wet: 0.45, roomSize: 0.86 },
  { id: 's2_r4_bd', name: '教堂', wet: 0.50, roomSize: 0.94 },
  { id: 's3_r1_bd', name: '立体声', wet: 0.30, roomSize: 0.62 },
  { id: 'spreader50_65ms', name: '室内', wet: 0.26, roomSize: 0.42 },
  { id: 'telephone', name: '电话', wet: 0.85, roomSize: 0.30 },
  { id: 'tim_omni_35_10_magnetic', name: '磁性立体声', wet: 0.36, roomSize: 0.68 },
]

export interface AudioDspConfig {
  loudnessEnable: boolean
  loudnessMode: LoudnessMode
  eqEnable: boolean
  eqBands: number[]
  pitchEnable: boolean
  pitchSemitones: number
  reverbEnable: boolean
  reverbPreset: ReverbPreset
  reverbWet: number
  reverbRoomSize: number
  surroundEnable: boolean
  surroundMode: SurroundMode
  surroundDistance: number
  surroundSpeed: number
}

export const parseEqBands = (raw?: string | null): number[] => {
  if (!raw) return [...DEFAULT_EQ_BANDS]
  try {
    const parsed = JSON.parse(raw)
    if (Array.isArray(parsed) && parsed.length === 10) {
      return parsed.map(v => {
        const n = Number(v)
        if (Number.isNaN(n)) return 0
        return Math.max(-12, Math.min(12, Math.round(n * 10) / 10))
      })
    }
  } catch {}
  return [...DEFAULT_EQ_BANDS]
}

export const applyAudioDspConfig = (config: AudioDspConfig) => {
  if (!AudioDspModule || typeof AudioDspModule.updateFullConfig !== 'function') return
  try {
    AudioDspModule.updateFullConfig({
      loudnessEnable: Boolean(config.loudnessEnable),
      loudnessMode: config.loudnessMode || 'standard',
      eqEnable: Boolean(config.eqEnable),
      eqBands: config.eqBands.slice(0, 10),
      pitchEnable: Boolean(config.pitchEnable),
      pitchSemitones: Number(config.pitchSemitones) || 0,
      reverbEnable: Boolean(config.reverbEnable),
      reverbPreset: config.reverbPreset || 'hall',
      reverbWet: Number(config.reverbWet) || 0.35,
      reverbRoomSize: Number(config.reverbRoomSize) || 0.65,
      surroundEnable: Boolean(config.surroundEnable),
      surroundMode: config.surroundMode || 'orbit',
      surroundDistance: Number(config.surroundDistance) || 5,
      surroundSpeed: Number(config.surroundSpeed) || 20,
    })
  } catch (err) {
    console.warn('applyAudioDspConfig error:', err)
  }
}
