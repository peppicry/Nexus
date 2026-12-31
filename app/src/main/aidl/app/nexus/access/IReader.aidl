package app.nexus.access;
interface IReader {
    void destroy() = 16777114;
    int identity() = 1;
    String read(int operation) = 2;
}
