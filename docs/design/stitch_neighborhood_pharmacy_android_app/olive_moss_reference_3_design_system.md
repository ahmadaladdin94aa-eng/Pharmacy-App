---
name: "Olive Moss"
description: "Grounded, organic pharmacy design system pairing crisp white and soft pebble-gray surfaces with earthy Olive Moss pill actions, horizontal thumbnail list cards, and a signature dark charcoal floating navigation dock."
---

## Overview

Olive Moss delivers a calm, grounded neighbourhood pharmacy experience inspired by modern botanical-wellness commerce. Crisp white surfaces (`#FFFFFF`) and soft pebble-gray (`#F2F3F0`) cards frame earthy **Olive Moss** (`#576532`) primary pills, horizontal medicine cards with clean thumbnails, and a signature **Deep Charcoal** (`#1B1E16`) floating navigation dock. Large `48px`–`56px` touch targets and tabular EGP pricing keep every screen effortless for elderly users.

## Colors

**Olive Moss** (`#576532`) serves as the single swappable brand primary with crisp white text (`5.6:1` contrast). **Soft Olive Tint** (`#E5EBD6`) highlights active dock pills and secondary containers with deep charcoal ink (`#1B1E16`).

```yaml
colors:
  brand-olive: "#576532"
  brand-charcoal: "#1B1E16"
  success: "#236B36"
  on-success: "#FFFFFF"
  success-container: "#D6F0DC"
  on-success-container: "#092912"
  light:
    primary: "#576532"
    on-primary: "#FFFFFF"
    primary-container: "#6C7C42"
    on-primary-container: "#FFFFFF"
    secondary: "#5B614D"
    on-secondary: "#FFFFFF"
    secondary-container: "#E5EBD6"
    on-secondary-container: "#1B1E16"
    tertiary: "#7A4200"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#FFE4C6"
    on-tertiary-container: "#2D1600"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#410002"
    background: "#FFFFFF"
    on-background: "#1B1E16"
    surface: "#FFFFFF"
    surface-dim: "#E0E2DC"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F3F4F0"
    surface-container: "#ECEEE8"
    surface-container-high: "#E4E7DF"
    surface-container-highest: "#DCE0D6"
    on-surface: "#1B1E16"
    surface-variant: "#E3E6DC"
    on-surface-variant: "#494D41"
    outline: "#707467"
    outline-variant: "#DCE0D6"
    inverse-surface: "#1B1E16"
    inverse-on-surface: "#F3F4F0"
    inverse-primary: "#B9C98A"
    shadow: "#000000"
    scrim: "#000000"
  dark:
    primary: "#B9C98A"
    on-primary: "#283310"
    primary-container: "#3F4D1E"
    on-primary-container: "#E5EBD6"
    secondary: "#C4C9B3"
    on-secondary: "#2D3222"
    secondary-container: "#434937"
    on-secondary-container: "#E5EBD6"
    tertiary: "#FFB873"
    on-tertiary: "#4A2800"
    tertiary-container: "#6D3D00"
    on-tertiary-container: "#FFE4C6"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    background: "#12140F"
    on-background: "#E4E6DF"
    surface: "#12140F"
    surface-dim: "#12140F"
    surface-bright: "#363A2F"
    surface-container-lowest: "#0D0F0B"
    surface-container-low: "#1B1E16"
    surface-container: "#21251B"
    surface-container-high: "#2B3024"
    surface-container-highest: "#363B2D"
    on-surface: "#E4E6DF"
    surface-variant: "#494D41"
    on-surface-variant: "#C5C9BC"
    outline: "#8E9285"
    outline-variant: "#494D41"
    inverse-surface: "#E4E6DF"
    inverse-on-surface: "#1B1E16"
    inverse-primary: "#576532"
    shadow: "#000000"
    scrim: "#000000"
```

## Typography

**Plus Jakarta Sans** powers clean, friendly headings and crisp UI controls, paired with **Spline Sans Mono** for tabular EGP pricing and order badges.

```yaml
typography:
  display-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 34px
    fontWeight: 700
    lineHeight: 42px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 19px
    fontWeight: 700
    lineHeight: 26px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 17px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 15px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 15px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-sm:
    fontFamily: "Spline Sans Mono"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.4px
```

## Layout & Spacing

Mobile-first `390px` layout on a strict `4px` base grid with `20px` page margins and `16px`–`24px` section gaps. Interactive buttons, search bars, and stepper controls maintain `48px`–`56px` touch targets.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 24px
  page-margin: 20px
```

## Elevation & Depth

Clean, grounded tonal separation: soft pebble-gray (`#F3F4F0`) cards sit cleanly on a pure white (`#FFFFFF`) canvas, anchored at the bottom by a high-contrast Deep Charcoal (`#1B1E16`) floating pill navigation dock.

## Shapes

Soft, approachable pill geometry: `20px` (`xl`) for hero banners, `16px` (`lg`) for medicine cards, `12px` (`md`) for thumbnails and inputs, and `9999px` (`full`) for all action buttons, category pills, search bars, and the floating charcoal dock.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 20px
  full: 9999px
```

## Motion & Micro-interaction

Calm, grounded transitions: `120ms ease-out` for pill presses and `200ms` for surface transitions.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

Warm, practical, and clear — verb-led CTAs ("Take Photo", "Order Again", "Add to Cart"), sentence-case headings, and tabular `EGP` pricing with zero promotional pop-ups.
