package cz.druheoci.voice

/** Stav poslechu pro UI (ikona mikrofonu, „Mluvte teď“). */
enum class ListenState {
  /** Neposloucháme. */
  IDLE,
  /** Spouští se rozpoznávač / přepíná se mikrofon. Ještě nemluvit. */
  PREPARING,
  /** Zazněl tón „mluvte teď“, posloucháme. */
  LISTENING,
  /** Máme přepis, vyhodnocuje se. */
  HEARD,
  /** Rozpoznávání selhalo (důvod v lastErrorText). */
  ERROR,
}
