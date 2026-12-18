package me.naptila.arkswitch;

oneway interface IProgressCallback {
    void onProgress(String stage, int done, int total);
}
