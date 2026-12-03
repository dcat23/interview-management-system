import React from 'react';
import { Hero } from '@feature/atroui-v2';

interface Props {
  params: Promise<{ [key: string]: string | string[] | undefined }>
}

export default async function Index(props: Props) {
  return (
    <Hero />
  );
}
