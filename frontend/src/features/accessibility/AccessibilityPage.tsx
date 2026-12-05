import React from 'react';
import { Card, CardContent, List, ListItem, ListItemText, Stack, Typography } from '@mui/material';

export default function AccessibilityPage() {
  return (
    <Stack spacing={3} sx={{ maxWidth: 720 }}>
      <Typography variant="h4" sx={{ fontWeight: 800 }}>
        راهنمای دسترسی‌پذیری همیار سلامت
      </Typography>
      <Card>
        <CardContent>
          <List>
            <ListItem>
              <ListItemText
                primary="پشتیبانی کامل از راست‌به‌چپ (RTL) و صفحه‌کلید"
                secondary="تمامی فرم‌ها، منوها و دکمه‌ها با کلید Tab و صفحه‌خوان‌ها سازگار هستند."
              />
            </ListItem>
            <ListItem>
              <ListItemText
                primary="کنتراست استاندارد رنگ‌ها"
                secondary="پالت رنگی سامانه بر اساس استانداردهای خوانایی طراحی شده است."
              />
            </ListItem>
          </List>
        </CardContent>
      </Card>
    </Stack>
  );
}
