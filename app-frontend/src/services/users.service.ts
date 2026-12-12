import { appServerApi } from './api';

export const usersService = {
  listUsers: async () => (await appServerApi.users.listUsers()).data,
  getUser: async (id: string) => (await appServerApi.users.getUser(id)).data,
  whoAmI: async () => (await appServerApi.users.getUser('me')).data,
};
