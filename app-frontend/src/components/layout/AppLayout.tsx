import { Outlet } from 'react-router-dom';
import { Flex } from '@mantine/core';
import Header from './header/Header';
import classes from './AppLayout.module.css';

export default function AppLayout() {
  return (
    <Flex direction="column" mih="100vh" className={classes.page}>
      <Header />
      <Flex
        component="main"
        direction="column"
        flex={1}
        mih={0}
        h="100%"
        style={{ backgroundImage: 'radial-gradient(circle at 20% 8%, rgba(70, 127, 247, 0.05), transparent 28%)' }}
      >
        <Outlet />
      </Flex>
    </Flex>
  );
}
