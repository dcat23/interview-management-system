//@ts-check

// eslint-disable-next-line @typescript-eslint/no-var-requires
const { composePlugins, withNx } = require('@nx/next');

/**
 * @type {import('@nx/next/plugins/with-nx').WithNxOptions}
 **/
const nextConfig = {
  // Container builds (the Dockerfile sets NEXT_OUTPUT=standalone): a
  // self-contained server in .next/standalone, tracing files from the
  // workspace root so feature libraries and root node_modules are included.
  // Other builds (nx serve, Vercel) are unchanged.
  ...(process.env.NEXT_OUTPUT === 'standalone' && {
    output: 'standalone',
    outputFileTracingRoot: require('path').join(__dirname, '../../'),
  }),
  serverExternalPackages: ['pino', 'pino-http', 'pino-pretty', 'thread-stream'],
  // Use this to set Nx-specific options
  // See: https://nx.dev/recipes/next/next-config-setup
  nx: {},
};

const plugins = [
  // Add more Next.js plugins to this list if needed.
  withNx,
];

module.exports = composePlugins(...plugins)(nextConfig);
