/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: [
    './index.html',
    './src/**/*.{js,jsx}',
  ],
  theme: {
    extend: {
      colors: {
        brand: {
          indigo: '#312E81',
          violet: '#4F46E5',
          'violet-hover': '#4338CA',
          teal: '#14B8A6',
          'teal-dark': '#0D9488',
          coral: '#F97316',
          'coral-dark': '#EA580C',
          canvas: '#FAFAFC',
          card: '#FFFFFF',
          border: '#E2E8F0',
        },
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif'],
      },
      boxShadow: {
        card: '0 1px 3px 0 rgba(15, 23, 42, 0.06), 0 1px 2px -1px rgba(15, 23, 42, 0.04)',
        'card-hover': '0 10px 25px -5px rgba(49, 46, 129, 0.08), 0 4px 10px -4px rgba(15, 23, 42, 0.05)',
      },
    },
  },
  plugins: [],
};
