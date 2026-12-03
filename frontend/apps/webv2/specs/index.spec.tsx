import React from 'react';
import { render } from '@testing-library/react';
import { Layout } from '../components/layout';

// Pages render the atroui-v2 feature's components, which reach server code
// (auth, backend actions) that jsdom can't load: test those in the feature.
describe('Layout', () => {
  it('should render its children', () => {
    const { getByText } = render(
      <Layout>
        <p>content</p>
      </Layout>,
    );
    expect(getByText('content')).toBeTruthy();
  });
});
