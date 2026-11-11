import React from 'react';
import { Container, Title, Text, Stack } from '@mantine/core';

const LandingPage: React.FC = () => {
  return (
    <Container size="lg" className="py-12">
      <Stack align="center" gap="md">
        <Title order={1} className="font-sans text-brand-500 font-bold text-3xl">
          Landing Page
        </Title>
        <Text c="slate.6" size="lg">
          Welcome to Reconditioning Assistant
        </Text>
      </Stack>
    </Container>
  );
};

export default LandingPage;
