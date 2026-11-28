import { BuiltWith } from "./components/BuiltWith";
import { Comparison } from "./components/Comparison";
import { Families } from "./components/Families";
import { Features } from "./components/Features";
import { Hero } from "./components/Hero";
import { HowItWorks } from "./components/HowItWorks";
import { Problem } from "./components/Problem";
import { Roadmap } from "./components/Roadmap";
import { Safety } from "./components/Safety";
import { SeeItWork } from "./components/SeeItWork";
import { SiteFooter } from "./components/SiteFooter";
import { SiteHeader } from "./components/SiteHeader";

export default function App() {
  return (
    <>
      <SiteHeader />
      <main id="main">
        <Hero />
        <Problem />
        <HowItWorks />
        <Features />
        <SeeItWork />
        <Families />
        <Safety />
        <Comparison />
        <BuiltWith />
        <Roadmap />
      </main>
      <SiteFooter />
    </>
  );
}
