/** @type {import('tailwindcss').Config} */
module.exports = {
  content: [
    "./src/main/resources/web/**/*.html",
    "./src/main/resources/web/**/*.js",
    "./src/main/java/**/*.java"
  ],
  theme: {
    extend: {
      colors: {
        slatebg: '#0b0f19',
        cardbg: 'rgba(17, 24, 39, 0.7)',
      }
    },
  },
  plugins: [],
}
