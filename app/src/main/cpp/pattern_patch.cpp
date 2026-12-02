#include "pattern_patch.h"
#include <cstring>

int replaceAllBytes(std::vector<uint8_t>& buf, const std::vector<uint8_t>& from, const std::vector<uint8_t>& to) {
    if (from.empty() || from.size() != to.size()) return -1;
    int count = 0;
    for (size_t i = 0; i + from.size() <= buf.size(); ++i) {
        if (std::memcmp(&buf[i], from.data(), from.size()) == 0) {
            std::memcpy(&buf[i], to.data(), to.size());
            ++count;
        }
    }
    return count;
}
