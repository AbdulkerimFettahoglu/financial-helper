---
name: sinch-brand-palette
description: Apply the Sinch palette from palette_overview.svg to UI design and frontend code. Use when the user requests Sinch branding or references this palette; do not apply it when another brand or palette is specified.
url: https://www.frontify.com/en/guide/brand-guidelines-examples
---

# Sinch brand palette

Use these color tokens when a UI should follow the palette represented by `src/main/resources/palette_overview.svg`. The values are embedded here so the skill also works in projects where that SVG is not present.

## Core colors

| Role | Color | Guidance |
| --- | --- | --- |
| Deep navy | `#0A273D` | Main dark surface, headings, and high emphasis text |
| Navy | `#1B3E65` | Secondary dark surface or secondary emphasis |
| Honey yellow | `#FFBE3C` | Selective highlights and accents; use dark text on it |
| Teal | `#059688` | Primary accent, links, and positive emphasis |
| Deep teal | `#007171` | Darker teal accents when more contrast is needed |
| Blue | `#3AA7EA` | Information and secondary highlights |
| Red | `#EF5858` | Error or destructive states |

## Supporting colors

- Mint: `#DCEDE1`; pale mint: `#A7D5C2`; soft teal: `#63B9A4`.
- Pale blue: `#DEF2FF`; blue tints: `#B2DDF8`, `#6EBBEE`.
- Pale yellow: `#FCECCB`, `#FFDF9E`, and `#FFCF6E`.
- Neutrals: `#F8F8F8`, `#F2F2F2`, `#E0E0E0`, `#CCCCCC`, `#595959`, `#000000`, and white.
- Red tints: `#FFE8E4`, `#FFB8B8`, and `#D13D42`.
- The graphic also contains warm brown shades (`#703E29`, `#A05735`, `#C7774C`, `#EA9666`, `#F5B486`). Reserve them for contexts where those warmer tones fit the content; they are not the default UI accent set.

## Applying the palette

- Keep most surfaces light and readable. Use `#F8F8F8`, white, or a very pale mint as surfaces, with deep navy for primary text.
- Use teal for primary interactive or data emphasis. Use honey yellow sparingly as an accent, with navy or black text for contrast.
- Use blue for informational states and red for errors. Do not communicate state by color alone.
- For tables, use a deep navy header with white text, neutral rows, and a subtle mint alternate row or summary highlight.
- Preserve the existing framework and component system. With Bootstrap, keep Bootstrap layout and component classes and override its semantic color variables with the palette. Limit custom CSS to token definitions and narrowly scoped details that Bootstrap cannot express.
- Check text contrast for the actual foreground/background pairing, especially with yellow, teal, and blue. Prefer dark navy text on pale tints and white text only on sufficiently dark colors.
- Treat this as a palette reference, not a mandate to use every swatch in every screen. Choose a small set that suits the interface and preserve any user-specified design direction.

## Source

The palette was read from `src/main/resources/palette_overview.svg`. If that file is available and a task depends on the precise grouping or intended use of a swatch, inspect the SVG before making assumptions. The hex values above remain the portable reference when the source image is absent.
