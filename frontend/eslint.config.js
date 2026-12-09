import js from '@eslint/js';
import prettier from 'eslint-config-prettier';
import tseslint from 'typescript-eslint';

export default tseslint.config(
  { ignores: ['dist/'] },
  { files: ['**/*.ts'] },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  prettier,
  {
    rules: {
      // Regla dura 15: `any` prohibido en el frontend
      '@typescript-eslint/no-explicit-any': 'error',
      // Sin console.log en código que se despliega (typescript-best-practices)
      'no-console': ['error', { allow: ['warn', 'error'] }],
    },
  },
);
