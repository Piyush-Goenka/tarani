import { useEffect, useRef } from "react";

const width = 1024;
const height = 480;

/** Layered strands suggest the shape of a voice. */
export function VoiceWave() {
  const canvas = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    if (typeof CanvasRenderingContext2D === "undefined") return;
    const context = canvas.current?.getContext("2d");
    if (!context) return;

    context.clearRect(0, 0, width, height);
    const color = context.createLinearGradient(0, height, width, 0);
    color.addColorStop(0, "rgba(136, 71, 85, 0)");
    color.addColorStop(0.22, "rgba(173, 88, 90, 0.54)");
    color.addColorStop(0.62, "rgba(126, 70, 136, 0.57)");
    color.addColorStop(0.86, "rgba(99, 70, 145, 0.54)");
    color.addColorStop(1, "rgba(99, 70, 145, 0)");
    context.strokeStyle = color;
    context.lineWidth = 1;

    for (let strand = 0; strand < 43; strand++) {
      const offset = (strand - 21) / 21;
      context.beginPath();
      for (let x = 0; x <= width; x += 4) {
        const progress = x / width;
        const envelope = Math.sin(Math.PI * progress) ** 1.35;
        const pulse = Math.sin(progress * 15 - 1.8 + offset * 1.15);
        const harmonic = Math.sin(progress * 31 + offset * 0.9) * 0.26;
        const y = height / 2 + envelope * (132 * (pulse + harmonic) + offset * 48);
        if (x === 0) context.moveTo(x, y);
        else context.lineTo(x, y);
      }
      context.stroke();
    }
  }, []);

  return <canvas ref={canvas} className="voice-wave" width={width} height={height} aria-hidden="true" />;
}
