import type { User } from '@api/model';
import { appServerApi } from './api';
import { authOptions } from './service-auth';

export class UsersService {
  async listUsers(accessToken?: string | null): Promise<User[]> {
    return (await appServerApi.listUsers(authOptions(accessToken))).data;
  }

  async getUser(userId: string, accessToken?: string | null): Promise<User> {
    return (await appServerApi.getUser(userId, authOptions(accessToken))).data;
  }

  async whoAmI (accessToken?: string | null): Promise<User> {
    return this.getUser('me', accessToken);
  }
}

export const usersService = new UsersService();
