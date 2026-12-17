/** A generated ring tone, so no audio file is needed. */
let audio: AudioContext | null = null;
let timer: ReturnType<typeof setInterval> | null = null;

/** Browsers allow sound only after the user has interacted with the page. */
export function unlockAudio(): void {
  if (typeof AudioContext === "undefined") return;
  audio ??= new AudioContext();
  if (audio.state === "suspended") void audio.resume();
}

function beep(): void {
  if (!audio || audio.state !== "running") return;
  for (const offset of [0, 0.5]) {
    const oscillator = audio.createOscillator();
    const gain = audio.createGain();
    oscillator.frequency.value = 480;
    gain.gain.value = 0.15;
    oscillator.connect(gain).connect(audio.destination);
    oscillator.start(audio.currentTime + offset);
    oscillator.stop(audio.currentTime + offset + 0.35);
  }
}

export function startRinging(): void {
  if (timer) return;
  beep();
  timer = setInterval(beep, 2000);
}

export function stopRinging(): void {
  if (timer) clearInterval(timer);
  timer = null;
}
