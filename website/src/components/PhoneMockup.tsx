import type { ReactNode } from "react";

export function PhoneMockup({ children, time, decorative = false }: {
  children: ReactNode;
  time: string;
  decorative?: boolean;
}) {
  return (
    <div className="phone" aria-hidden={decorative || undefined}>
      <div className="phone__screen">
        <div className="phone__status" aria-hidden="true">
          <span>{time}</span>
          <span className="phone__camera" />
          <span className="phone__battery" />
        </div>
        {children}
        <div className="phone__gesture" aria-hidden="true" />
      </div>
    </div>
  );
}
