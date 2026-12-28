import { useMemo, useState } from 'react'
import { TouchableOpacity, View } from 'react-native'
import Text from '@/components/common/Text'
import CheckBox from '@/components/common/CheckBox'
import Slider from '@/components/common/Slider'
import { useTheme } from '@/store/theme/hook'
import { useSettingValue } from '@/store/setting/hook'
import { updateSetting } from '@/core/common'
import { useI18n } from '@/lang'
import { createStyle } from '@/utils/tools'
import {
  applyAudioDspConfig,
  DEFAULT_EQ_BANDS,
  EQ_BAND_LABELS,
  EQ_PRESETS,
  parseEqBands,
  REVERB_PRESETS,
  type AudioDspConfig,
  type LoudnessMode,
  type ReverbPreset,
  type SurroundMode,
} from '@/utils/nativeModules/audioDsp'
import styles from './style'

const LOUDNESS_MODES: LoudnessMode[] = ['gentle', 'standard', 'strong']
const SURROUND_MODES: SurroundMode[] = ['orbit', 'wide']

const SettingAudioDsp = () => {
  const theme = useTheme()
  const t = useI18n()

  const loudnessEnable = useSettingValue('player.loudnessEnable')
  const loudnessMode = useSettingValue('player.loudnessMode')
  const eqEnable = useSettingValue('player.eqEnable')
  const eqBandsRaw = useSettingValue('player.eqBands')

  const pitchEnable = useSettingValue('player.pitchEnable')
  const pitchSemitones = useSettingValue('player.pitchSemitones')

  const surroundEnable = useSettingValue('player.surroundEnable')
  const surroundMode = useSettingValue('player.surroundMode')
  const surroundDistance = useSettingValue('player.surroundDistance')
  const surroundSpeed = useSettingValue('player.surroundSpeed')

  const reverbEnable = useSettingValue('player.reverbEnable')
  const reverbPreset = useSettingValue('player.reverbPreset')
  const reverbWet = useSettingValue('player.reverbWet')
  const reverbRoomSize = useSettingValue('player.reverbRoomSize')

  const savedBands = useMemo(() => parseEqBands(eqBandsRaw), [eqBandsRaw])
  const [liveBands, setLiveBands] = useState<number[] | null>(null)
  const [livePitch, setLivePitch] = useState<number | null>(null)
  const [liveDist, setLiveDist] = useState<number | null>(null)
  const [liveSpeed, setLiveSpeed] = useState<number | null>(null)
  const [liveWet, setLiveWet] = useState<number | null>(null)
  const [liveRoom, setLiveRoom] = useState<number | null>(null)

  const displayBands = liveBands ?? savedBands
  const displayPitch = livePitch ?? pitchSemitones
  const displayDist = liveDist ?? surroundDistance
  const displaySpeed = liveSpeed ?? surroundSpeed
  const displayWet = liveWet ?? reverbWet
  const displayRoom = liveRoom ?? reverbRoomSize

  const syncNative = (next: Partial<AudioDspConfig>) => {
    applyAudioDspConfig({
      loudnessEnable: next.loudnessEnable ?? loudnessEnable,
      loudnessMode: next.loudnessMode ?? loudnessMode,
      eqEnable: next.eqEnable ?? eqEnable,
      eqBands: next.eqBands ?? displayBands,
      pitchEnable: next.pitchEnable ?? pitchEnable,
      pitchSemitones: next.pitchSemitones ?? displayPitch,
      reverbEnable: next.reverbEnable ?? reverbEnable,
      reverbPreset: next.reverbPreset ?? reverbPreset,
      reverbWet: next.reverbWet ?? displayWet,
      reverbRoomSize: next.reverbRoomSize ?? displayRoom,
      surroundEnable: next.surroundEnable ?? surroundEnable,
      surroundMode: next.surroundMode ?? surroundMode,
      surroundDistance: next.surroundDistance ?? displayDist,
      surroundSpeed: next.surroundSpeed ?? displaySpeed,
    })
  }

  // ---- 1. 智能响度平衡 ----
  const handleToggleLoudness = (checked: boolean) => {
    updateSetting({ 'player.loudnessEnable': checked })
    syncNative({ loudnessEnable: checked })
  }

  const handleSelectMode = (mode: LoudnessMode) => {
    updateSetting({ 'player.loudnessMode': mode })
    syncNative({ loudnessMode: mode })
  }

  // ---- 2. 10 段均衡器 ----
  const handleToggleEq = (checked: boolean) => {
    updateSetting({ 'player.eqEnable': checked })
    syncNative({ eqEnable: checked })
  }

  const handleSelectPreset = (bands: number[]) => {
    const next = [...bands]
    setLiveBands(null)
    updateSetting({
      'player.eqEnable': true,
      'player.eqBands': JSON.stringify(next),
    })
    syncNative({ eqEnable: true, eqBands: next })
  }

  const handleResetEq = () => {
    const next = [...DEFAULT_EQ_BANDS]
    setLiveBands(null)
    updateSetting({ 'player.eqBands': JSON.stringify(next) })
    syncNative({ eqBands: next })
  }

  const handleBandChange = (index: number, val: number) => {
    const rounded = Math.round(val * 2) / 2
    const next = [...displayBands]
    next[index] = rounded
    setLiveBands(next)
    syncNative({ eqBands: next })
  }

  const handleBandComplete = (index: number, val: number) => {
    const rounded = Math.round(val * 2) / 2
    const next = [...displayBands]
    next[index] = rounded
    setLiveBands(null)
    updateSetting({ 'player.eqBands': JSON.stringify(next) })
    syncNative({ eqBands: next })
  }

  // ---- 3. 音调升降调节 ----
  const handleTogglePitch = (checked: boolean) => {
    updateSetting({ 'player.pitchEnable': checked })
    syncNative({ pitchEnable: checked })
  }

  const handlePitchChange = (val: number) => {
    const rounded = Math.round(val * 2) / 2
    setLivePitch(rounded)
    syncNative({ pitchSemitones: rounded })
  }

  const handlePitchComplete = (val: number) => {
    const rounded = Math.round(val * 2) / 2
    setLivePitch(null)
    updateSetting({ 'player.pitchSemitones': rounded })
    syncNative({ pitchSemitones: rounded })
  }

  const handleResetPitch = () => {
    setLivePitch(null)
    updateSetting({ 'player.pitchSemitones': 0 })
    syncNative({ pitchSemitones: 0 })
  }

  // ---- 4. 3D 立体环绕（需使用耳机）----
  const handleToggleSurround = (checked: boolean) => {
    updateSetting({ 'player.surroundEnable': checked })
    syncNative({ surroundEnable: checked })
  }

  const handleSelectSurroundMode = (mode: SurroundMode) => {
    updateSetting({ 'player.surroundMode': mode })
    syncNative({ surroundMode: mode })
  }

  const handleDistChange = (val: number) => {
    const rounded = Math.round(val)
    setLiveDist(rounded)
    syncNative({ surroundDistance: rounded })
  }

  const handleDistComplete = (val: number) => {
    const rounded = Math.round(val)
    setLiveDist(null)
    updateSetting({ 'player.surroundDistance': rounded })
    syncNative({ surroundDistance: rounded })
  }

  const handleSpeedChange = (val: number) => {
    const rounded = Math.round(val)
    setLiveSpeed(rounded)
    syncNative({ surroundSpeed: rounded })
  }

  const handleSpeedComplete = (val: number) => {
    const rounded = Math.round(val)
    setLiveSpeed(null)
    updateSetting({ 'player.surroundSpeed': rounded })
    syncNative({ surroundSpeed: rounded })
  }

  // ---- 5. 环境混响音效 ----
  const handleToggleReverb = (checked: boolean) => {
    updateSetting({ 'player.reverbEnable': checked })
    syncNative({ reverbEnable: checked })
  }

  const handleSelectReverbPreset = (preset: ReverbPreset, wet: number, roomSize: number) => {
    setLiveWet(null)
    setLiveRoom(null)
    updateSetting({
      'player.reverbPreset': preset,
      'player.reverbWet': wet,
      'player.reverbRoomSize': roomSize,
    })
    syncNative({ reverbPreset: preset, reverbWet: wet, reverbRoomSize: roomSize })
  }

  const handleWetChange = (val: number) => {
    const rounded = Math.round(val * 20) / 20
    setLiveWet(rounded)
    syncNative({ reverbWet: rounded })
  }

  const handleWetComplete = (val: number) => {
    const rounded = Math.round(val * 20) / 20
    setLiveWet(null)
    updateSetting({ 'player.reverbWet': rounded })
    syncNative({ reverbWet: rounded })
  }

  const handleRoomChange = (val: number) => {
    const rounded = Math.round(val * 20) / 20
    setLiveRoom(rounded)
    syncNative({ reverbRoomSize: rounded })
  }

  const handleRoomComplete = (val: number) => {
    const rounded = Math.round(val * 20) / 20
    setLiveRoom(null)
    updateSetting({ 'player.reverbRoomSize': rounded })
    syncNative({ reverbRoomSize: rounded })
  }

  return (
    <>
      {/* 1. 智能响度平衡 */}
      <View style={styles.container}>
        <Text>{t('play_detail_setting_loudness')}</Text>
        <View style={styles.content}>
          <CheckBox
            marginBottom={3}
            check={loudnessEnable}
            label={t('play_detail_setting_loudness_enable')}
            onChange={handleToggleLoudness}
          />
        </View>
        {loudnessEnable
          ? (
            <View style={styles.list}>
              {LOUDNESS_MODES.map(mode => (
                <CheckBox
                  key={mode}
                  marginBottom={3}
                  check={loudnessMode === mode}
                  label={t(`play_detail_setting_loudness_${mode}`)}
                  onChange={() => { handleSelectMode(mode) }}
                  need
                />
              ))}
            </View>
            )
          : null}
      </View>

      {/* 2. 10 段均衡器 */}
      <View style={styles.container}>
        <View style={localStyles.headerRow}>
          <Text>{t('play_detail_setting_eq')}</Text>
          {eqEnable
            ? (
              <TouchableOpacity
                style={[localStyles.resetBtn, { backgroundColor: theme['c-button-background'] }]}
                onPress={handleResetEq}
              >
                <Text size={12} color={theme['c-button-font']}>{t('play_detail_setting_eq_reset')}</Text>
              </TouchableOpacity>
              )
            : null}
        </View>

        <View style={styles.content}>
          <CheckBox
            marginBottom={3}
            check={eqEnable}
            label={t('play_detail_setting_eq_enable')}
            onChange={handleToggleEq}
          />
        </View>

        {eqEnable
          ? (
            <View style={localStyles.subPanel}>
              <View style={localStyles.presetWrap}>
                {EQ_PRESETS.map(preset => (
                  <TouchableOpacity
                    key={preset.id}
                    style={[localStyles.presetBtn, { backgroundColor: theme['c-button-background'] }]}
                    onPress={() => { handleSelectPreset(preset.bands) }}
                  >
                    <Text size={12} color={theme['c-button-font']}>{preset.name}</Text>
                  </TouchableOpacity>
                ))}
              </View>

              {EQ_BAND_LABELS.map((freq, idx) => {
                const val = displayBands[idx] ?? 0
                const labelVal = val > 0 ? `+${val.toFixed(1)}` : val.toFixed(1)
                return (
                  <View key={freq} style={localStyles.sliderRow}>
                    <Text style={localStyles.freqLabel} size={12} color={theme['c-font-label']}>{freq}</Text>
                    <View style={localStyles.sliderWrap}>
                      <Slider
                        minimumValue={-12}
                        maximumValue={12}
                        step={0.5}
                        value={val}
                        onValueChange={v => { handleBandChange(idx, v) }}
                        onSlidingComplete={v => { handleBandComplete(idx, v) }}
                      />
                    </View>
                    <Text style={localStyles.valLabel} size={12} color={theme['c-font-label']}>{labelVal}</Text>
                  </View>
                )
              })}
            </View>
            )
          : null}
      </View>

      {/* 3. 音调升降调节 */}
      <View style={styles.container}>
        <View style={localStyles.headerRow}>
          <Text>{t('play_detail_setting_pitch')}</Text>
          {pitchEnable
            ? (
              <TouchableOpacity
                style={[localStyles.resetBtn, { backgroundColor: theme['c-button-background'] }]}
                onPress={handleResetPitch}
              >
                <Text size={12} color={theme['c-button-font']}>{t('play_detail_setting_eq_reset')}</Text>
              </TouchableOpacity>
              )
            : null}
        </View>
        <View style={styles.content}>
          <CheckBox
            marginBottom={3}
            check={pitchEnable}
            label={t('play_detail_setting_pitch_enable')}
            onChange={handleTogglePitch}
          />
        </View>
        {pitchEnable
          ? (
            <View style={localStyles.subPanel}>
              <View style={localStyles.sliderRow}>
                <Text style={localStyles.paramLabel} size={12} color={theme['c-font-label']}>半音</Text>
                <View style={localStyles.sliderWrap}>
                  <Slider
                    minimumValue={-12}
                    maximumValue={12}
                    step={0.5}
                    value={displayPitch}
                    onValueChange={handlePitchChange}
                    onSlidingComplete={handlePitchComplete}
                  />
                </View>
                <Text style={localStyles.valLabel} size={12} color={theme['c-font-label']}>
                  {displayPitch > 0 ? `+${displayPitch.toFixed(1)}` : displayPitch.toFixed(1)}
                </Text>
              </View>
            </View>
            )
          : null}
      </View>

      {/* 4. 3D 立体环绕（需使用耳机） */}
      <View style={styles.container}>
        <Text>{t('play_detail_setting_surround')}</Text>
        <View style={styles.content}>
          <CheckBox
            marginBottom={3}
            check={surroundEnable}
            label={t('play_detail_setting_surround_enable')}
            onChange={handleToggleSurround}
          />
        </View>
        {surroundEnable
          ? (
            <View style={localStyles.subPanel}>
              <View style={styles.list}>
                {SURROUND_MODES.map(mode => (
                  <CheckBox
                    key={mode}
                    marginBottom={3}
                    check={surroundMode === mode}
                    label={t(`play_detail_setting_surround_${mode}`)}
                    onChange={() => { handleSelectSurroundMode(mode) }}
                    need
                  />
                ))}
              </View>
              <View style={localStyles.sliderRow}>
                <Text style={localStyles.paramLabel} size={12} color={theme['c-font-label']}>
                  {t('play_detail_setting_surround_distance')}
                </Text>
                <View style={localStyles.sliderWrap}>
                  <Slider
                    minimumValue={1}
                    maximumValue={10}
                    step={1}
                    value={displayDist}
                    onValueChange={handleDistChange}
                    onSlidingComplete={handleDistComplete}
                  />
                </View>
                <Text style={localStyles.valLabel} size={12} color={theme['c-font-label']}>{displayDist}</Text>
              </View>
              {surroundMode === 'orbit'
                ? (
                  <View style={localStyles.sliderRow}>
                    <Text style={localStyles.paramLabel} size={12} color={theme['c-font-label']}>
                      {t('play_detail_setting_surround_speed')}
                    </Text>
                    <View style={localStyles.sliderWrap}>
                      <Slider
                        minimumValue={1}
                        maximumValue={50}
                        step={1}
                        value={displaySpeed}
                        onValueChange={handleSpeedChange}
                        onSlidingComplete={handleSpeedComplete}
                      />
                    </View>
                    <Text style={localStyles.valLabel} size={12} color={theme['c-font-label']}>{displaySpeed}</Text>
                  </View>
                  )
                : null}
            </View>
            )
          : null}
      </View>

      {/* 5. 环境混响音效 */}
      <View style={styles.container}>
        <Text>{t('play_detail_setting_reverb')}</Text>
        <View style={styles.content}>
          <CheckBox
            marginBottom={3}
            check={reverbEnable}
            label={t('play_detail_setting_reverb_enable')}
            onChange={handleToggleReverb}
          />
        </View>
        {reverbEnable
          ? (
            <View style={localStyles.subPanel}>
              <View style={localStyles.presetWrap}>
                {REVERB_PRESETS.map(p => {
                  const active = reverbPreset === p.id
                  return (
                    <TouchableOpacity
                      key={p.id}
                      style={[
                        localStyles.presetBtn,
                        { backgroundColor: active ? theme['c-primary-background-active'] : theme['c-button-background'] },
                      ]}
                      onPress={() => { handleSelectReverbPreset(p.id, p.wet, p.roomSize) }}
                    >
                      <Text size={12} color={active ? theme['c-primary-font'] : theme['c-button-font']}>{p.name}</Text>
                    </TouchableOpacity>
                  )
                })}
              </View>
              <View style={localStyles.sliderRow}>
                <Text style={localStyles.paramLabel} size={12} color={theme['c-font-label']}>
                  {t('play_detail_setting_reverb_wet')}
                </Text>
                <View style={localStyles.sliderWrap}>
                  <Slider
                    minimumValue={0}
                    maximumValue={1}
                    step={0.05}
                    value={displayWet}
                    onValueChange={handleWetChange}
                    onSlidingComplete={handleWetComplete}
                  />
                </View>
                <Text style={localStyles.valLabel} size={12} color={theme['c-font-label']}>
                  {`${Math.round(displayWet * 100)}%`}
                </Text>
              </View>
              {reverbPreset !== 'telephone'
                ? (
                  <View style={localStyles.sliderRow}>
                    <Text style={localStyles.paramLabel} size={12} color={theme['c-font-label']}>
                      {t('play_detail_setting_reverb_room')}
                    </Text>
                    <View style={localStyles.sliderWrap}>
                      <Slider
                        minimumValue={0.2}
                        maximumValue={1}
                        step={0.05}
                        value={displayRoom}
                        onValueChange={handleRoomChange}
                        onSlidingComplete={handleRoomComplete}
                      />
                    </View>
                    <Text style={localStyles.valLabel} size={12} color={theme['c-font-label']}>
                      {`${Math.round(displayRoom * 100)}%`}
                    </Text>
                  </View>
                  )
                : null}
            </View>
            )
          : null}
      </View>
    </>
  )
}

const localStyles = createStyle({
  headerRow: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  resetBtn: {
    paddingLeft: 10,
    paddingRight: 10,
    paddingTop: 3,
    paddingBottom: 3,
    borderRadius: 4,
  },
  subPanel: {
    width: '100%',
    paddingTop: 4,
  },
  presetWrap: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    marginBottom: 8,
  },
  presetBtn: {
    paddingLeft: 9,
    paddingRight: 9,
    paddingTop: 4,
    paddingBottom: 4,
    borderRadius: 4,
    marginRight: 6,
    marginBottom: 6,
  },
  sliderRow: {
    width: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    marginBottom: 2,
  },
  freqLabel: {
    width: 34,
    textAlign: 'left',
  },
  paramLabel: {
    width: 58,
    textAlign: 'left',
  },
  sliderWrap: {
    flex: 1,
  },
  valLabel: {
    width: 44,
    textAlign: 'right',
  },
})

export default SettingAudioDsp
