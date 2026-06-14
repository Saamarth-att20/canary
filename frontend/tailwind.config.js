/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        // Surface — Wiz-style dark charcoal/navy, NOT pure black
        ink: {
          950: '#0B0E14',  // page bg
          900: '#11151E',  // panel / card
          850: '#161B26',  // raised / hover
          800: '#1C2230',  // input / nested
          700: '#252C3B',  // border
          600: '#323A4D',  // border-strong
          500: '#3F4859',
        },
        // Severity — the only saturated colors, used sparingly like Wiz
        sev: {
          critical: '#F0436E',
          high:     '#FF8A3D',
          medium:   '#F5C04E',
          low:      '#4FB286',
          info:     '#5B8DEF',
        },
        // Accent — single restrained blue for interactive elements
        accent: {
          DEFAULT: '#5B8DEF',
          hover:   '#6E9BF2',
          dim:     '#3A4A6B',
        },
        bone: {
          DEFAULT: '#E4E7EC',
          dim:     '#9AA3B2',
          muted:   '#646E80',
        },
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['"JetBrains Mono"', '"IBM Plex Mono"', 'monospace'],
      },
      fontSize: {
        '2xs': ['0.6875rem', { lineHeight: '1rem' }],
      },
      borderRadius: {
        DEFAULT: '6px',
        lg: '8px',
      },
    },
  },
  plugins: [],
};
