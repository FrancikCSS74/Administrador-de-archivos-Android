package com.example.filemanager;

interface IStorageService {
    void destroy() = 16777114;
    String grantStorageAccess(String packageName) = 1;
}
