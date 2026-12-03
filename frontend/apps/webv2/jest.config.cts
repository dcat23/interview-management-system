const nextJest = require('next/jest.js');

const createJestConfig = nextJest({
  // The app directory: nx runs jest from the workspace root
  dir: __dirname,
});

const config = {
  displayName: 'webv2',
  preset: '../../jest.preset.js',
  transform: {
    '^(?!.*\\.(js|jsx|ts|tsx|css|json)$)': '@nx/react/plugins/jest',
  },
  moduleFileExtensions: ['ts', 'tsx', 'js', 'jsx'],
  coverageDirectory: '../../coverage/apps/webv2',
  testEnvironment: 'jsdom',
};

module.exports = createJestConfig(config);
