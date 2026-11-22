import type { User } from '@api/model';
import { appServerApi } from './api';

export class UsersService {
  async listUsers(): Promise<User[]> {
    return (await appServerApi.listUsers()).data;
  }

  async getUser(userId: string): Promise<User> {
    return (await appServerApi.getUser(userId)).data;
  }

  async whoAmI (): Promise<User> {
    return this.getUser('me');
  }
}

export const usersService = new UsersService();
